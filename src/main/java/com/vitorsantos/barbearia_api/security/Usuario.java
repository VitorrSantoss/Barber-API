package com.vitorsantos.barbearia_api.security;

import java.util.Objects;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.exception.AcessoNegadoException;

/**
 * Usuário da requisição atual, extraído do token JWT.
 *
 * O token carrega o id no "sub" e o tipo na claim "tipo". As regras de "só o
 * dono pode ver" ficam aqui, para os controllers aplicarem a mesma regra em
 * todo lugar.
 */
public record Usuario(TipoUsuario tipo, Long id) {

  public static final String CLAIM_TIPO = "tipo";

  public static final Usuario ANONIMO = new Usuario(TipoUsuario.ANONIMO, null);
  public static final Usuario SISTEMA = new Usuario(TipoUsuario.SISTEMA, null);

  /** Usuário autenticado na requisição atual, ou {@link #ANONIMO}. */
  public static Usuario atual() {
    Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
    if (autenticacao instanceof JwtAuthenticationToken token) {
      return deJwt(token.getToken());
    }
    return ANONIMO;
  }

  /**
   * Autor de uma alteração, para a auditoria: sem usuário autenticado quem
   * alterou foi o próprio sistema (jobs agendados).
   */
  public static Usuario autorAtual() {
    Usuario usuario = atual();
    return usuario.tipo() == TipoUsuario.ANONIMO ? SISTEMA : usuario;
  }

  /** @throws IllegalArgumentException se o token não tiver tipo/sub válidos */
  public static Usuario deJwt(Jwt jwt) {
    TipoUsuario tipo = TipoUsuario.valueOf(Objects.requireNonNull(jwt.getClaimAsString(CLAIM_TIPO)));
    if (tipo != TipoUsuario.BARBEIRO && tipo != TipoUsuario.CLIENTE) {
      throw new IllegalArgumentException("Tipo de usuário inválido no token: " + tipo);
    }
    return new Usuario(tipo, Long.valueOf(jwt.getSubject()));
  }

  public boolean isBarbeiro() {
    return tipo == TipoUsuario.BARBEIRO;
  }

  public boolean isCliente() {
    return tipo == TipoUsuario.CLIENTE;
  }

  /** Barbeiros (balcão) e o sistema enxergam e alteram tudo. */
  public boolean temAcessoTotal() {
    return tipo == TipoUsuario.BARBEIRO || tipo == TipoUsuario.SISTEMA;
  }

  public boolean isCliente(Long clienteId) {
    return isCliente() && id.equals(clienteId);
  }

  /**
   * Barbeiro pode tudo; cliente só o que é dele.
   *
   * @throws AcessoNegadoException (403) caso contrário
   */
  public void exigirAcessoAoCliente(Long clienteId) {
    if (!temAcessoTotal() && !isCliente(clienteId)) {
      throw new AcessoNegadoException(
          "Você só pode acessar os seus próprios dados e agendamentos.", ErrorCode.ACESSO_NEGADO);
    }
  }
}
