package com.vitorsantos.barbearia_api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** O profile prod se recusa a subir com configuração insegura. */
class ValidacaoConfiguracaoProducaoTest {

  private static final String JWT_FORTE = "um-segredo-bem-longo-com-mais-de-32-caracteres";

  @Test
  void configuracaoSeguraPassa() {
    assertThat(ValidacaoConfiguracaoProducao.verificar(
        JWT_FORTE, List.of("https://barbearia.com.br"), "barbearia_app", "senha-forte-1234"))
        .isEmpty();
  }

  @Test
  void apontaCadaProblema() {
    List<String> problemas = ValidacaoConfiguracaoProducao.verificar(
        "curto", List.of("http://localhost:5173", "*"), "root", "123");

    assertThat(problemas).hasSize(5);
    assertThat(String.join("\n", problemas))
        .contains("JWT_SECRET")
        .contains("http://localhost:5173")
        .contains("'*'")
        .contains("root")
        .contains("DB_PASSWORD");
  }

  @Test
  void exigeOrigemDoFront() {
    assertThat(ValidacaoConfiguracaoProducao.verificar(JWT_FORTE, List.of(), "app", "senha-forte-1234"))
        .singleElement().asString().contains("CORS_ALLOWED_ORIGINS");
  }
}
