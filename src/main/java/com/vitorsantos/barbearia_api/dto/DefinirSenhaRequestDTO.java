package com.vitorsantos.barbearia_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Define ou redefine a senha de um barbeiro (feito por outro barbeiro). */
public record DefinirSenhaRequestDTO(
    @NotBlank(message = "A nova senha é obrigatória")
    @Pattern(regexp = "^[0-9]{6}$", message = "A nova senha deve ter 6 dígitos")
    String novaSenha) {
}
