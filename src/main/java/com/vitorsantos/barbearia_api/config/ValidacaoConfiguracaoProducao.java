package com.vitorsantos.barbearia_api.config;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.vitorsantos.barbearia_api.security.JwtConfig;

import lombok.extern.slf4j.Slf4j;

/**
 * No profile prod, impede a API de subir com configuração insegura. É
 * melhor não subir do que subir aberta: cada problema encontrado aparece na
 * mensagem de erro do boot.
 */
@Slf4j
@Component
@Profile("prod")
public class ValidacaoConfiguracaoProducao implements InitializingBean {

  private final String segredoJwt;
  private final List<String> origensCors;
  private final String usuarioBanco;
  private final String senhaBanco;
  private final String senhasIniciais;

  public ValidacaoConfiguracaoProducao(
      @Value("${app.jwt.segredo:}") String segredoJwt,
      @Value("${app.cors.allowed-origins:}") List<String> origensCors,
      @Value("${spring.datasource.username:}") String usuarioBanco,
      @Value("${spring.datasource.password:}") String senhaBanco,
      @Value("${app.barbeiros.senhas-iniciais:}") String senhasIniciais) {
    this.segredoJwt = segredoJwt;
    this.origensCors = origensCors;
    this.usuarioBanco = usuarioBanco;
    this.senhaBanco = senhaBanco;
    this.senhasIniciais = senhasIniciais;
  }

  @Override
  public void afterPropertiesSet() {
    List<String> problemas = verificar(segredoJwt, origensCors, usuarioBanco, senhaBanco);
    if (!problemas.isEmpty()) {
      throw new IllegalStateException("Configuração de produção insegura:\n - " + String.join("\n - ", problemas));
    }
    if (senhasIniciais != null && !senhasIniciais.isBlank()) {
      log.warn("BARBEIROS_SENHAS_INICIAIS está definido. Depois que os barbeiros entrarem e trocarem a senha, "
          + "esvazie essa variável.");
    }
    log.info("Configuração de produção verificada");
  }

  /** @return a lista de problemas (vazia = tudo certo) */
  static List<String> verificar(String segredoJwt, List<String> origensCors, String usuarioBanco, String senhaBanco) {
    List<String> problemas = new ArrayList<>();

    if (segredoJwt == null || segredoJwt.getBytes(StandardCharsets.UTF_8).length < JwtConfig.TAMANHO_MINIMO_SEGREDO) {
      problemas.add("JWT_SECRET precisa ter pelo menos %d caracteres (gere com: openssl rand -base64 48)"
          .formatted(JwtConfig.TAMANHO_MINIMO_SEGREDO));
    }

    List<String> origens = origensCors == null ? List.of()
        : origensCors.stream().map(String::strip).filter(o -> !o.isEmpty()).toList();
    if (origens.isEmpty()) {
      problemas.add("CORS_ALLOWED_ORIGINS precisa ter o domínio do front (ex: https://barbearia.com.br)");
    }
    for (String origem : origens) {
      if (origem.contains("*") || !origem.startsWith("https://") || origem.contains("localhost")
          || origem.contains("127.0.0.1")) {
        problemas.add("Origem de CORS não permitida em produção: '%s' (use só https://seu-dominio)".formatted(origem));
      }
    }

    if (usuarioBanco == null || usuarioBanco.isBlank() || usuarioBanco.equalsIgnoreCase("root")) {
      problemas.add("DB_USERNAME não pode ser root: crie um usuário só para a aplicação (scripts/criar_usuario_banco.sql)");
    }
    if (senhaBanco == null || senhaBanco.length() < 12) {
      problemas.add("DB_PASSWORD precisa ter pelo menos 12 caracteres");
    }
    return problemas;
  }
}
