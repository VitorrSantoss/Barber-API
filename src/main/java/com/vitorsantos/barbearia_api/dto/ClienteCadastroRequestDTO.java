package com.vitorsantos.barbearia_api.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Primeiro acesso do cliente pelo celular: cria o cadastro (ou, se o
 * telefone foi cadastrado no balcão e ainda não tem PIN, só define o PIN).
 */
public record ClienteCadastroRequestDTO(

    @NotBlank(message = "O nome é obrigatório")
    @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres")
    String nome,

    @NotBlank(message = "O telefone é obrigatório")
    @Pattern(regexp = "^[0-9]{11}$", message = "O telefone deve conter 11 dígitos (DDD + número)")
    String numero,

    @NotBlank(message = "O PIN é obrigatório")
    @Pattern(regexp = "^[0-9]{4}$", message = "O PIN deve ter 4 dígitos")
    String pin,

    @NotNull(message = "O aceite da política de privacidade é obrigatório")
    @AssertTrue(message = "É preciso aceitar a política de privacidade")
    Boolean aceitePrivacidade) {

  public ClienteCadastroRequestDTO {
    nome = nome == null ? null : nome.strip();
    numero = ClienteRequestDTO.normalizarTelefone(numero);
  }
}
