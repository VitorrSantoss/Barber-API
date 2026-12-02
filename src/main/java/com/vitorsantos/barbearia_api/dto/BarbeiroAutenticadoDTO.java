package com.vitorsantos.barbearia_api.dto;

import java.time.Instant;

/** Resposta do login do barbeiro: o token e os dados dele. */
public record BarbeiroAutenticadoDTO(String token, Instant expiraEm, BarbeiroResponseDTO barbeiro) {
}
