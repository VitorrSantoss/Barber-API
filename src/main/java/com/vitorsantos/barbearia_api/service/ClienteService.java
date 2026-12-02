package com.vitorsantos.barbearia_api.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.vitorsantos.barbearia_api.dto.ClienteAutenticadoDTO;
import com.vitorsantos.barbearia_api.dto.ClienteCadastroRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteLoginRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteResponseDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.exception.ConflitoDeRegraException;
import com.vitorsantos.barbearia_api.exception.NaoAutorizadoException;
import com.vitorsantos.barbearia_api.exception.ResourceNotFoundException;
import com.vitorsantos.barbearia_api.models.Cliente;
import com.vitorsantos.barbearia_api.repository.AgendamentoRepository;
import com.vitorsantos.barbearia_api.repository.ClienteRepository;
import com.vitorsantos.barbearia_api.security.LimitadorDeTentativas;
import com.vitorsantos.barbearia_api.security.TokenService;

import lombok.extern.slf4j.Slf4j;

/**
 * Clientes: cadastro (no balcão ou pelo próprio celular), login por
 * telefone + PIN e remoção/anonimização.
 *
 * O PIN tem só 4 dígitos (10 mil combinações), então o login dele é
 * protegido em duas frentes: por IP (como o do barbeiro) e por telefone
 * (impede tentar todos os PINs de um cliente a partir de vários IPs).
 */
@Slf4j
@Service
public class ClienteService {

  /** Resultado do cadastro pelo celular: novo = criou o cliente (201); senão só definiu o PIN (200). */
  public record ResultadoCadastro(ClienteAutenticadoDTO autenticado, boolean novo) {
  }

  private final ClienteRepository clienteRepository;
  private final AgendamentoRepository agendamentoRepository;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokenService;
  private final String versaoPolitica;
  private final LimitadorDeTentativas tentativasPorIp;
  private final LimitadorDeTentativas tentativasPorTelefone;

  public ClienteService(
      ClienteRepository clienteRepository,
      AgendamentoRepository agendamentoRepository,
      PasswordEncoder passwordEncoder,
      TokenService tokenService,
      Clock clock,
      @Value("${app.privacidade.versao:1.0}") String versaoPolitica,
      @Value("${app.auth.max-tentativas}") int maxTentativasPorIp,
      @Value("${app.auth.bloqueio-segundos}") long bloqueioIpSegundos,
      @Value("${app.auth.cliente-max-tentativas-por-telefone:5}") int maxTentativasPorTelefone,
      @Value("${app.auth.cliente-bloqueio-telefone-segundos:300}") long bloqueioTelefoneSegundos) {
    this.clienteRepository = clienteRepository;
    this.agendamentoRepository = agendamentoRepository;
    this.passwordEncoder = passwordEncoder;
    this.tokenService = tokenService;
    this.versaoPolitica = versaoPolitica;
    this.tentativasPorIp = new LimitadorDeTentativas(
        clock, maxTentativasPorIp, Duration.ofSeconds(bloqueioIpSegundos));
    this.tentativasPorTelefone = new LimitadorDeTentativas(
        clock, maxTentativasPorTelefone, Duration.ofSeconds(bloqueioTelefoneSegundos));
  }

  // ───────────────────────────── Consultas (balcão) ─────────────────────

  @Transactional(readOnly = true)
  public Page<ClienteResponseDTO> listarClientes(String busca, Pageable pageable) {
    Page<Cliente> pagina = busca == null || busca.isBlank()
        ? clienteRepository.findByRemovidoEmIsNull(pageable)
        : clienteRepository.findByRemovidoEmIsNullAndNomeContainingIgnoreCase(busca.strip(), pageable);
    return pagina.map(ClienteResponseDTO::fromEntity);
  }

  @Transactional(readOnly = true)
  public ClienteResponseDTO buscarPorId(Long id) {
    return ClienteResponseDTO.fromEntity(buscarOuFalhar(id));
  }

  @Transactional(readOnly = true)
  public ClienteResponseDTO buscarPorTelefone(String telefone) {
    String numero = ClienteRequestDTO.normalizarTelefone(telefone);
    return clienteRepository.findByNumeroAndRemovidoEmIsNull(numero)
        .map(ClienteResponseDTO::fromEntity)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Cliente não encontrado com o telefone: " + numero,
            ErrorCode.CLIENTE_NAO_ENCONTRADO));
  }

  // ───────────────────────────── Cadastro ───────────────────────────────

  /** Cadastro feito no balcão: o cliente fica sem PIN até o primeiro acesso pelo celular. */
  @Transactional
  public ClienteResponseDTO cadastrarCliente(ClienteRequestDTO dto) {
    // dto.numero() já chega normalizado (só dígitos) pelo compact
    // constructor do ClienteRequestDTO.
    if (clienteRepository.existsByNumero(dto.numero())) {
      throw telefoneDuplicado(dto.numero());
    }
    return ClienteResponseDTO.fromEntity(salvarNovo(Cliente.novo(dto.nome(), dto.numero(), versaoPolitica)));
  }

  /**
   * Primeiro acesso pelo celular. Se o telefone ainda não existe, cria o
   * cliente; se existe mas foi cadastrado no balcão (sem PIN), define o PIN
   * e atualiza o nome. Telefone que já tem PIN: 409 (o cliente deve entrar,
   * ou pedir ao balcão para apagar o PIN).
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ResultadoCadastro cadastrarComPin(ClienteCadastroRequestDTO dto) {
    Cliente existente = clienteRepository.findByNumeroAndRemovidoEmIsNull(dto.numero())
        .flatMap(c -> clienteRepository.findByIdForUpdate(c.getId()))
        .orElse(null);

    if (existente != null) {
      if (existente.getPinHash() != null) {
        throw telefoneDuplicado(dto.numero());
      }
      existente.setNome(dto.nome());
      existente.setPinHash(passwordEncoder.encode(dto.pin()));
      existente.registrarConsentimento(versaoPolitica);
      existente.registrarAcesso();
      log.info("Cliente {} criou o PIN de acesso", existente.getId());
      return new ResultadoCadastro(autenticar(existente), false);
    }

    Cliente novo = Cliente.novo(dto.nome(), dto.numero(), versaoPolitica);
    novo.setPinHash(passwordEncoder.encode(dto.pin()));
    Cliente salvo = salvarNovo(novo);
    log.info("Cliente {} se cadastrou pelo celular", salvo.getId());
    return new ResultadoCadastro(autenticar(salvo), true);
  }

  // ───────────────────────────── Login ──────────────────────────────────

  /**
   * @param origem IP de quem tenta entrar
   * @throws ResourceNotFoundException (404) telefone sem cadastro
   * @throws ConflitoDeRegraException  (409 PIN_NAO_DEFINIDO) cliente ainda sem PIN
   * @throws NaoAutorizadoException    (401 PIN_INCORRETO)
   * @throws com.vitorsantos.barbearia_api.exception.LimiteTentativasException (429)
   */
  @Transactional
  public ClienteAutenticadoDTO login(ClienteLoginRequestDTO dto, String origem) {
    tentativasPorIp.verificar(origem);
    tentativasPorTelefone.verificar(dto.numero());

    Cliente cliente = clienteRepository.findByNumeroAndRemovidoEmIsNull(dto.numero())
        .orElseThrow(() -> new ResourceNotFoundException(
            "Não há cadastro com esse telefone.", ErrorCode.CLIENTE_NAO_ENCONTRADO));

    if (cliente.getPinHash() == null) {
      throw new ConflitoDeRegraException(
          "Esse telefone ainda não tem PIN. Crie o seu PIN para entrar.", ErrorCode.PIN_NAO_DEFINIDO);
    }

    if (!passwordEncoder.matches(dto.pin(), cliente.getPinHash())) {
      tentativasPorIp.registrarFalha(origem);
      tentativasPorTelefone.registrarFalha(dto.numero());
      throw new NaoAutorizadoException("PIN incorreto.", ErrorCode.PIN_INCORRETO);
    }

    tentativasPorIp.registrarSucesso(origem);
    tentativasPorTelefone.registrarSucesso(dto.numero());
    cliente.registrarAcesso();
    return autenticar(cliente);
  }

  /** O balcão apaga o PIN de um cliente que esqueceu: ele cria outro no próximo acesso. */
  @Transactional
  public void removerPin(Long id) {
    Cliente cliente = buscarOuFalhar(id);
    cliente.setPinHash(null);
    tentativasPorTelefone.registrarSucesso(cliente.getNumero());
    log.info("PIN do cliente {} apagado pelo balcão", id);
  }

  // ───────────────────────────── Remoção ────────────────────────────────

  /**
   * Remove o cliente: apaga de vez se ele nunca teve atendimento; se tem
   * histórico, anonimiza (para não quebrar o histórico dos barbeiros).
   * Bloqueado enquanto houver agendamento em aberto.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void deletarCliente(Long id) {
    Cliente cliente = clienteRepository.findByIdForUpdate(id)
        .orElseThrow(() -> clienteNaoEncontrado(id));

    if (agendamentoRepository.existsByClienteIdAndStatusAgendamentoIn(id, StatusAgendamento.EM_ABERTO)) {
      throw new ConflitoDeRegraException(
          "O cliente possui agendamento em aberto. Cancele ou finalize antes de removê-lo.",
          ErrorCode.CLIENTE_COM_ATENDIMENTO_ATIVO);
    }

    removerOuAnonimizar(cliente);
  }

  /**
   * Usado pelo job de limpeza: remove um cliente inativo SE, depois de
   * travado, ele ainda estiver inativo e sem agendamento em aberto (ele
   * pode ter entrado na fila entre a busca dos candidatos e agora).
   *
   * @return true se o cliente foi removido/anonimizado
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public boolean removerSeInativo(Long id, LocalDateTime dataLimite) {
    Cliente cliente = clienteRepository.findByIdForUpdate(id).orElse(null);

    if (cliente == null
        || !cliente.getUltimoLogin().isBefore(dataLimite)
        || agendamentoRepository.existsByClienteIdAndStatusAgendamentoIn(id, StatusAgendamento.EM_ABERTO)) {
      return false;
    }

    removerOuAnonimizar(cliente);
    return true;
  }

  /** Busca um cliente não removido ou lança 404. */
  Cliente buscarOuFalhar(Long id) {
    return clienteRepository.findByIdAndRemovidoEmIsNull(id)
        .orElseThrow(() -> clienteNaoEncontrado(id));
  }

  /** Mesmo que {@link #buscarOuFalhar}, mas com SELECT ... FOR UPDATE. */
  Cliente buscarParaAtualizacaoOuFalhar(Long id) {
    return clienteRepository.findByIdForUpdate(id)
        .orElseThrow(() -> clienteNaoEncontrado(id));
  }

  // ───────────────────────────── utilitários ────────────────────────────

  private ClienteAutenticadoDTO autenticar(Cliente cliente) {
    TokenService.TokenEmitido token = tokenService.emitirParaCliente(cliente.getId());
    return new ClienteAutenticadoDTO(token.token(), token.expiraEm(), ClienteResponseDTO.fromEntity(cliente));
  }

  private Cliente salvarNovo(Cliente cliente) {
    try {
      // saveAndFlush: se outra requisição cadastrou o mesmo telefone entre
      // a checagem e aqui, a constraint única do banco barra agora.
      return clienteRepository.saveAndFlush(cliente);
    } catch (DataIntegrityViolationException ex) {
      throw telefoneDuplicado(cliente.getNumero());
    }
  }

  private void removerOuAnonimizar(Cliente cliente) {
    if (agendamentoRepository.existsByClienteId(cliente.getId())) {
      cliente.anonimizar();
      log.info("Cliente {} anonimizado (possui histórico de atendimentos)", cliente.getId());
    } else {
      clienteRepository.delete(cliente);
      log.info("Cliente {} removido", cliente.getId());
    }
  }

  private ResourceNotFoundException clienteNaoEncontrado(Long id) {
    return new ResourceNotFoundException("Cliente não encontrado com o ID: " + id, ErrorCode.CLIENTE_NAO_ENCONTRADO);
  }

  private ConflitoDeRegraException telefoneDuplicado(String numero) {
    return new ConflitoDeRegraException(
        "Já existe um cliente cadastrado com o telefone: " + numero,
        ErrorCode.TELEFONE_DUPLICADO);
  }
}
