package com.vitorsantos.barbearia_api.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Emite os tokens de acesso. O barbeiro recebe um token curto (um turno de
 * trabalho); o cliente, um token longo, para não precisar entrar de novo a
 * cada visita.
 */
@Service
public class TokenService {

  /** Token emitido e o instante em que ele expira. */
  public record TokenEmitido(String token, Instant expiraEm) {
  }

  private final JwtEncoder encoder;
  private final Clock clock;
  private final Duration validadeBarbeiro;
  private final Duration validadeCliente;

  public TokenService(
      JwtEncoder encoder,
      Clock clock,
      @Value("${app.jwt.validade-barbeiro:12h}") Duration validadeBarbeiro,
      @Value("${app.jwt.validade-cliente:30d}") Duration validadeCliente) {
    this.encoder = encoder;
    this.clock = clock;
    this.validadeBarbeiro = validadeBarbeiro;
    this.validadeCliente = validadeCliente;
  }

  public TokenEmitido emitirParaBarbeiro(Long barbeiroId) {
    return emitir(TipoUsuario.BARBEIRO, barbeiroId, validadeBarbeiro);
  }

  public TokenEmitido emitirParaCliente(Long clienteId) {
    return emitir(TipoUsuario.CLIENTE, clienteId, validadeCliente);
  }

  private TokenEmitido emitir(TipoUsuario tipo, Long id, Duration validade) {
    Instant agora = clock.instant();
    Instant expiraEm = agora.plus(validade);
    JwtClaimsSet claims = JwtClaimsSet.builder()
        .issuer(JwtConfig.EMISSOR)
        .subject(String.valueOf(id))
        .issuedAt(agora)
        .expiresAt(expiraEm)
        .claim(Usuario.CLAIM_TIPO, tipo.name())
        .build();
    JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
    String token = encoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
    return new TokenEmitido(token, expiraEm);
  }
}
