package com.vitorsantos.barbearia_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** O barbeiro troca a própria senha, confirmando a atual. */
public record AlterarSenhaRequestDTO(
    @NotBlank(message = "A senha atual é obrigatória")
    @Pattern(regexp = "^[0-9]{6}$", message = "A senha atual deve ter 6 dígitos")
    String senhaAtual,

    @NotBlank(message = "A nova senha é obrigatória")
    @Pattern(regexp = "^[0-9]{6}$", message = "A nova senha deve ter 6 dígitos")
    String novaSenha) {
}
