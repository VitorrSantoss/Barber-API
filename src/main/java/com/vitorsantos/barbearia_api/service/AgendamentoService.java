package com.vitorsantos.barbearia_api.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.vitorsantos.barbearia_api.dto.AgendamentoRequestDTO;
import com.vitorsantos.barbearia_api.dto.AgendamentoResponseDTO;
import com.vitorsantos.barbearia_api.dto.HistoricoAgendamentoDTO;
import com.vitorsantos.barbearia_api.dto.HorarioOcupadoDTO;
import com.vitorsantos.barbearia_api.dto.MeuAgendamentoDTO;
import com.vitorsantos.barbearia_api.dto.PosicaoFilaDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.exception.ConflitoDeRegraException;
import com.vitorsantos.barbearia_api.exception.ResourceNotFoundException;
import com.vitorsantos.barbearia_api.exception.ValidacaoException;
import com.vitorsantos.barbearia_api.models.Agendamento;
import com.vitorsantos.barbearia_api.models.Barbeiro;
import com.vitorsantos.barbearia_api.models.Cliente;
import com.vitorsantos.barbearia_api.models.Servico;
import com.vitorsantos.barbearia_api.repository.AgendamentoRepository;

@Service
public class AgendamentoService {

  /** Duração usada para agendamentos antigos, anteriores ao cadastro de serviços. */
  static final int DURACAO_PADRAO_MINUTOS = 30;

  /** Maior duração de serviço aceita (ServicoRequestDTO): janela para achar sobreposições. */
  private static final int DURACAO_MAXIMA_MINUTOS = 600;

  private static final int ENCERRADOS_RECENTES_DO_CLIENTE = 20;

  private final AgendamentoRepository agendamentoRepository;
  private final ClienteService clienteService;
  private final BarbeiroService barbeiroService;
  private final ServicoService servicoService;
  private final FilaService filaService;
  private final AuditoriaService auditoriaService;
  private final Clock clock;
  private final int maxFuturosPorCliente;
  private final int maxDiasAntecedencia;

  public AgendamentoService(
      AgendamentoRepository agendamentoRepository,
      ClienteService clienteService,
      BarbeiroService barbeiroService,
      ServicoService servicoService,
      FilaService filaService,
      AuditoriaService auditoriaService,
      Clock clock,
      @Value("${app.agendamentos.max-futuros-por-cliente:3}") int maxFuturosPorCliente,
      @Value("${app.agendamentos.max-dias-antecedencia:60}") int maxDiasAntecedencia) {
    this.agendamentoRepository = agendamentoRepository;
    this.clienteService = clienteService;
    this.barbeiroService = barbeiroService;
    this.servicoService = servicoService;
    this.filaService = filaService;
    this.auditoriaService = auditoriaService;
    this.clock = clock;
    this.maxFuturosPorCliente = maxFuturosPorCliente;
    this.maxDiasAntecedencia = maxDiasAntecedencia;
  }

  // ───────────────────────────── Consultas ─────────────────────────────

  /** Listagem paginada do balcão; todos os filtros são opcionais. Intervalo de datas [de, ate). */
  @Transactional(readOnly = true)
  public Page<AgendamentoResponseDTO> listarAgendamentos(Long barbeiroId, Long clienteId, StatusAgendamento status,
      LocalDateTime de, LocalDateTime ate, Pageable pageable) {
    return agendamentoRepository.buscar(barbeiroId, clienteId, status, de, ate, pageable)
        .map(AgendamentoResponseDTO::fromEntity);
  }

  @Transactional(readOnly = true)
  public AgendamentoResponseDTO buscarPorId(Long id) {
    return AgendamentoResponseDTO.fromEntity(buscarOuFalhar(id));
  }

  @Transactional(readOnly = true)
  public PosicaoFilaDTO consultarPosicao(Long id) {
    return filaService.consultarPosicao(buscarOuFalhar(id));
  }

  /**
   * Agendamentos do cliente logado: todos os que estão em aberto e os
   * últimos encerrados, mais recentes primeiro, com a posição na fila de
   * quem está AGUARDANDO.
   */
  @Transactional(readOnly = true)
  public List<MeuAgendamentoDTO> listarDoCliente(Long clienteId) {
    clienteService.buscarOuFalhar(clienteId);
    List<Agendamento> agendamentos = new ArrayList<>(agendamentoRepository
        .findByClienteIdAndStatusAgendamentoInOrderByDataHoraDesc(
            clienteId, StatusAgendamento.EM_ABERTO, PageRequest.of(0, 100)));
    agendamentos.addAll(agendamentoRepository.findByClienteIdAndStatusAgendamentoInOrderByDataHoraDesc(
        clienteId, List.of(StatusAgendamento.FINALIZADO, StatusAgendamento.CANCELADO),
        PageRequest.of(0, ENCERRADOS_RECENTES_DO_CLIENTE)));
    agendamentos.sort(Comparator.comparing(Agendamento::getDataHora).reversed()
        .thenComparing(Agendamento::getId, Comparator.reverseOrder()));

    return agendamentos.stream()
        .map(a -> MeuAgendamentoDTO.de(
            AgendamentoResponseDTO.fromEntity(a),
            a.getStatusAgendamento() == StatusAgendamento.AGUARDANDO ? filaService.consultarPosicao(a) : null))
        .toList();
  }

  /** Agenda do barbeiro: tudo que está em aberto + o que foi finalizado ou cancelado hoje. */
  @Transactional(readOnly = true)
  public List<AgendamentoResponseDTO> agendaDoBarbeiro(Long barbeiroId) {
    barbeiroService.buscarOuFalhar(barbeiroId);
    LocalDateTime inicioDoDia = LocalDate.now(clock).atStartOfDay();
    return agendamentoRepository.findAgendaDoBarbeiro(barbeiroId, StatusAgendamento.EM_ABERTO, inicioDoDia).stream()
        .map(AgendamentoResponseDTO::fromEntity)
        .toList();
  }

  /** Horários já marcados (AGENDADO) de um barbeiro num dia, sem dados de quem marcou. */
  @Transactional(readOnly = true)
  public List<HorarioOcupadoDTO> horariosOcupados(Long barbeiroId, LocalDate data) {
    barbeiroService.buscarOuFalhar(barbeiroId);
    LocalDateTime inicio = data.atStartOfDay();
    return agendamentoRepository
        .findMarcadosDoBarbeiroEntre(barbeiroId, StatusAgendamento.AGENDADO, inicio, inicio.plusDays(1)).stream()
        .map(a -> new HorarioOcupadoDTO(a.getDataHora(), fimDe(a)))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<HistoricoAgendamentoDTO> historico(Long id) {
    buscarOuFalhar(id);
    return auditoriaService.listar(id);
  }

  // ───────────────────────────── Alterações ────────────────────────────

  /**
   * Horário marcado: nasce AGENDADO e não afeta a fila ainda — o job
   * automático o coloca na fila quando a data/hora chegar.
   *
   * O barbeiro fica travado (FOR UPDATE) durante a checagem de conflito,
   * então dois clientes não conseguem marcar o mesmo horário ao mesmo tempo.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AgendamentoResponseDTO cadastrarAgendamento(AgendamentoRequestDTO dto) {
    Cliente cliente = clienteService.buscarParaAtualizacaoOuFalhar(dto.clienteId());
    Barbeiro barbeiro = barbeiroService.buscarParaAtualizacaoOuFalhar(dto.barbeiroId());
    Servico servico = servicoService.buscarOuFalhar(dto.servicoId());

    filaService.validarBarbeiroAtivo(barbeiro);
    filaService.validarServicoAtivo(servico);
    validarAntecedencia(dto.dataHora());
    validarLimiteDoCliente(cliente);
    validarHorarioLivre(barbeiro, dto.dataHora(), servico.getDuracaoMinutos());

    cliente.registrarAcesso();
    Agendamento agendamento = agendamentoRepository.save(
        Agendamento.agendar(cliente, barbeiro, servico, dto.dataHora()));
    auditoriaService.registrar(agendamento, null);
    return AgendamentoResponseDTO.fromEntity(agendamento);
  }

  /**
   * Transição manual de status (ex: EM_ATENDIMENTO -> FINALIZADO, feita
   * pelo barbeiro). As regras da fila ficam no FilaService.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AgendamentoResponseDTO atualizarStatus(Long id, StatusAgendamento novoStatus) {
    Agendamento agendamento = buscarOuFalhar(id);
    return AgendamentoResponseDTO.fromEntity(filaService.mudarStatus(agendamento, novoStatus));
  }

  /**
   * Confirmação de presença não muda status nem a ordem da fila — é só o
   * selo que o barbeiro vê.
   */
  @Transactional
  public AgendamentoResponseDTO confirmarPresenca(Long id) {
    Agendamento agendamento = buscarOuFalhar(id);
    agendamento.confirmarPresenca();
    agendamento.getCliente().registrarAcesso();
    return AgendamentoResponseDTO.fromEntity(agendamentoRepository.saveAndFlush(agendamento));
  }

  // ───────────────────────────── Regras ────────────────────────────────

  private void validarAntecedencia(LocalDateTime dataHora) {
    if (dataHora.isAfter(LocalDateTime.now(clock).plusDays(maxDiasAntecedencia))) {
      throw new ValidacaoException(
          "Só é possível marcar horário com até %d dias de antecedência.".formatted(maxDiasAntecedencia),
          ErrorCode.AGENDAMENTO_MUITO_DISTANTE);
    }
  }

  private void validarLimiteDoCliente(Cliente cliente) {
    long futuros = agendamentoRepository.countByClienteIdAndStatusAgendamento(
        cliente.getId(), StatusAgendamento.AGENDADO);
    if (futuros >= maxFuturosPorCliente) {
      throw new ConflitoDeRegraException(
          "Você já tem %d horário(s) marcado(s). Cancele um antes de marcar outro.".formatted(futuros),
          ErrorCode.LIMITE_AGENDAMENTOS);
    }
  }

  /** O novo horário [inicio, inicio + duração) não pode se sobrepor a outro horário marcado do barbeiro. */
  private void validarHorarioLivre(Barbeiro barbeiro, LocalDateTime inicio, int duracaoMinutos) {
    LocalDateTime fim = inicio.plusMinutes(duracaoMinutos);
    boolean ocupado = agendamentoRepository.findMarcadosDoBarbeiroEntre(
        barbeiro.getId(), StatusAgendamento.AGENDADO, inicio.minusMinutes(DURACAO_MAXIMA_MINUTOS), fim).stream()
        .anyMatch(outro -> outro.getDataHora().isBefore(fim) && inicio.isBefore(fimDe(outro)));
    if (ocupado) {
      throw new ConflitoDeRegraException(
          "O barbeiro %s já tem um horário marcado nesse período. Escolha outro horário."
              .formatted(barbeiro.getNome()),
          ErrorCode.HORARIO_INDISPONIVEL);
    }
  }

  private static LocalDateTime fimDe(Agendamento agendamento) {
    int duracao = agendamento.getServico() == null
        ? DURACAO_PADRAO_MINUTOS
        : agendamento.getServico().getDuracaoMinutos();
    return agendamento.getDataHora().plusMinutes(duracao);
  }

  private Agendamento buscarOuFalhar(Long id) {
    return agendamentoRepository.findComDetalhesById(id)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Agendamento não encontrado com o ID: " + id,
            ErrorCode.AGENDAMENTO_NAO_ENCONTRADO));
  }
}
