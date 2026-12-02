package com.vitorsantos.barbearia_api.dto;

import java.time.Instant;

/** Resposta do login/cadastro do cliente: o token e os dados dele. */
public record ClienteAutenticadoDTO(String token, Instant expiraEm, ClienteResponseDTO cliente) {
}
