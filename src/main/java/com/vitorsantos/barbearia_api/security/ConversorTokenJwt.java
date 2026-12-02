package com.vitorsantos.barbearia_api.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.vitorsantos.barbearia_api.repository.BarbeiroRepository;
import com.vitorsantos.barbearia_api.repository.ClienteRepository;

import lombok.RequiredArgsConstructor;

/**
 * Transforma um JWT válido em usuário autenticado (ROLE_BARBEIRO ou
 * ROLE_CLIENTE), conferindo no banco se ele ainda pode entrar: um barbeiro
 * desativado ou um cliente removido perde o acesso na hora, mesmo com um
 * token que ainda não expirou.
 */
@Component
@RequiredArgsConstructor
public class ConversorTokenJwt implements Converter<Jwt, AbstractAuthenticationToken> {

  private final BarbeiroRepository barbeiroRepository;
  private final ClienteRepository clienteRepository;

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    Usuario usuario;
    try {
      usuario = Usuario.deJwt(jwt);
    } catch (RuntimeException ex) {
      throw new InvalidBearerTokenException("Token sem identificação válida");
    }

    boolean podeEntrar = switch (usuario.tipo()) {
      case BARBEIRO -> barbeiroRepository.existsByIdAndAtivoTrue(usuario.id());
      case CLIENTE -> clienteRepository.existsByIdAndRemovidoEmIsNull(usuario.id());
      default -> false;
    };
    if (!podeEntrar) {
      throw new InvalidBearerTokenException("O usuário deste token não está mais ativo");
    }

    return new JwtAuthenticationToken(
        jwt, List.of(new SimpleGrantedAuthority("ROLE_" + usuario.tipo().name())), jwt.getSubject());
  }
}
