package com.vitorsantos.barbearia_api.security;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import lombok.extern.slf4j.Slf4j;

/**
 * Tokens JWT assinados com HMAC-SHA256 por um segredo da própria API
 * (JWT_SECRET). Não há servidor de identidade externo: a API emite e confere
 * os próprios tokens.
 */
@Slf4j
@Configuration
public class JwtConfig {

  public static final String EMISSOR = "barbearia-api";
  public static final int TAMANHO_MINIMO_SEGREDO = 32;

  @Bean
  SecretKey chaveJwt(@Value("${app.jwt.segredo:}") String segredo) {
    byte[] bytes;
    if (segredo == null || segredo.isBlank()) {
      bytes = new byte[TAMANHO_MINIMO_SEGREDO];
      new SecureRandom().nextBytes(bytes);
      log.warn("JWT_SECRET não definido: usando um segredo aleatório. Os tokens deixam de valer quando a API "
          + "reiniciar. Defina JWT_SECRET (obrigatório em produção).");
    } else {
      bytes = segredo.getBytes(StandardCharsets.UTF_8);
      if (bytes.length < TAMANHO_MINIMO_SEGREDO) {
        throw new IllegalStateException(
            "JWT_SECRET precisa ter pelo menos %d caracteres".formatted(TAMANHO_MINIMO_SEGREDO));
      }
    }
    return new SecretKeySpec(bytes, "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey chaveJwt) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(chaveJwt));
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey chaveJwt) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(chaveJwt)
        .macAlgorithm(MacAlgorithm.HS256)
        .build();
    // expiração (exp/nbf) + emissor precisa ser esta API
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMISSOR));
    return decoder;
  }
}
