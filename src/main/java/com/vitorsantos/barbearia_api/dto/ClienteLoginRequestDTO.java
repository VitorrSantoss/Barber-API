package com.vitorsantos.barbearia_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Login do cliente: telefone + PIN de 4 dígitos que ele mesmo criou. */
public record ClienteLoginRequestDTO(

    @NotBlank(message = "O telefone é obrigatório")
    @Pattern(regexp = "^[0-9]{11}$", message = "O telefone deve conter 11 dígitos (DDD + número)")
    String numero,

    @NotBlank(message = "O PIN é obrigatório")
    @Pattern(regexp = "^[0-9]{4}$", message = "O PIN deve ter 4 dígitos")
    String pin) {

  public ClienteLoginRequestDTO {
    numero = ClienteRequestDTO.normalizarTelefone(numero);
  }
}
