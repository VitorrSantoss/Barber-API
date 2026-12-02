package com.vitorsantos.barbearia_api.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vitorsantos.barbearia_api.dto.BarbeiroAutenticadoDTO;
import com.vitorsantos.barbearia_api.dto.BarbeiroResponseDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.exception.ConflitoDeRegraException;
import com.vitorsantos.barbearia_api.exception.LimiteTentativasException;
import com.vitorsantos.barbearia_api.exception.NaoAutorizadoException;
import com.vitorsantos.barbearia_api.exception.ResourceNotFoundException;
import com.vitorsantos.barbearia_api.models.Barbeiro;
import com.vitorsantos.barbearia_api.repository.BarbeiroRepository;
import com.vitorsantos.barbearia_api.security.LimitadorDeTentativas;
import com.vitorsantos.barbearia_api.security.TokenService;

import lombok.extern.slf4j.Slf4j;

/**
 * Login do balcão do barbeiro por senha numérica. A tela só pede a senha,
 * então ela identifica o barbeiro: por isso cada senha é única entre os
 * barbeiros. No banco fica apenas o hash BCrypt. O login devolve um token
 * JWT que libera as rotas do balcão.
 *
 * Contra força bruta (são só 1 milhão de combinações), depois de
 * {@code app.auth.max-tentativas} erros seguidos vindos do mesmo IP o login
 * fica bloqueado por {@code app.auth.bloqueio-segundos}. O controle é em
 * memória: vale para uma instância da API.
 */
@Slf4j
@Service
public class BarbeiroAuthService {

  private final BarbeiroRepository barbeiroRepository;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokenService;
  private final LimitadorDeTentativas tentativasPorIp;

  public BarbeiroAuthService(
      BarbeiroRepository barbeiroRepository,
      PasswordEncoder passwordEncoder,
      TokenService tokenService,
      Clock clock,
      @Value("${app.auth.max-tentativas}") int maxTentativas,
      @Value("${app.auth.bloqueio-segundos}") long bloqueioSegundos) {
    this.barbeiroRepository = barbeiroRepository;
    this.passwordEncoder = passwordEncoder;
    this.tokenService = tokenService;
    this.tentativasPorIp = new LimitadorDeTentativas(clock, maxTentativas, Duration.ofSeconds(bloqueioSegundos));
  }

  /**
   * @param origem IP de quem tenta entrar, para o limite de tentativas
   * @throws LimiteTentativasException se a origem está bloqueada (429)
   * @throws NaoAutorizadoException    se nenhuma senha de barbeiro ativo confere (401)
   */
  @Transactional(readOnly = true)
  public BarbeiroAutenticadoDTO login(String senha, String origem) {
    tentativasPorIp.verificar(origem);

    Barbeiro encontrado = buscarPelaSenha(senha);
    if (encontrado == null) {
      tentativasPorIp.registrarFalha(origem);
      throw new NaoAutorizadoException("Senha incorreta.", ErrorCode.SENHA_INCORRETA);
    }

    tentativasPorIp.registrarSucesso(origem);
    log.info("Barbeiro {} entrou no balcão", encontrado.getId());
    TokenService.TokenEmitido token = tokenService.emitirParaBarbeiro(encontrado.getId());
    return new BarbeiroAutenticadoDTO(token.token(), token.expiraEm(), BarbeiroResponseDTO.fromEntity(encontrado));
  }

  /**
   * O próprio barbeiro troca a senha, confirmando a atual. Erros contam
   * para o bloqueio por tentativas, como no login.
   */
  @Transactional
  public void alterarPropriaSenha(Long barbeiroId, String senhaAtual, String novaSenha, String origem) {
    tentativasPorIp.verificar(origem);
    Barbeiro barbeiro = barbeiroRepository.findById(barbeiroId)
        .orElseThrow(() -> new NaoAutorizadoException("Barbeiro não encontrado.", ErrorCode.NAO_AUTENTICADO));
    if (barbeiro.getSenhaHash() == null || !passwordEncoder.matches(senhaAtual, barbeiro.getSenhaHash())) {
      tentativasPorIp.registrarFalha(origem);
      throw new NaoAutorizadoException("A senha atual está incorreta.", ErrorCode.SENHA_INCORRETA);
    }
    tentativasPorIp.registrarSucesso(origem);
    definirSenha(barbeiro, novaSenha);
    log.info("Barbeiro {} trocou a própria senha", barbeiroId);
  }

  /** Outro barbeiro define/redefine a senha (barbeiro novo ou senha esquecida). */
  @Transactional
  public void redefinirSenha(Long barbeiroId, String novaSenha) {
    Barbeiro barbeiro = barbeiroRepository.findById(barbeiroId)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Barbeiro não encontrado com o ID: " + barbeiroId, ErrorCode.BARBEIRO_NAO_ENCONTRADO));
    definirSenha(barbeiro, novaSenha);
    log.info("Senha do barbeiro {} redefinida", barbeiroId);
  }

  /**
   * Define a senha de um barbeiro. A senha precisa ser única, já que é ela
   * que identifica o barbeiro no login.
   */
  @Transactional
  public void definirSenha(Barbeiro barbeiro, String senha) {
    boolean emUsoPorOutro = barbeiroRepository.findAll().stream()
        .filter(outro -> !outro.getId().equals(barbeiro.getId()))
        .anyMatch(outro -> outro.getSenhaHash() != null && passwordEncoder.matches(senha, outro.getSenhaHash()));
    if (emUsoPorOutro) {
      throw new ConflitoDeRegraException(
          "Essa senha já pertence a outro barbeiro. Escolha outra.", ErrorCode.SENHA_EM_USO);
    }
    barbeiro.setSenhaHash(passwordEncoder.encode(senha));
    barbeiroRepository.save(barbeiro);
  }

  /** Confere contra todos de propósito (sem parar no primeiro) para o tempo de resposta não revelar nada. */
  private Barbeiro buscarPelaSenha(String senha) {
    List<Barbeiro> ativos = barbeiroRepository.findByAtivoTrueOrderByNomeAsc();
    Barbeiro encontrado = null;
    for (Barbeiro barbeiro : ativos) {
      if (barbeiro.getSenhaHash() != null && passwordEncoder.matches(senha, barbeiro.getSenhaHash())) {
        encontrado = barbeiro;
      }
    }
    return encontrado;
  }
}
