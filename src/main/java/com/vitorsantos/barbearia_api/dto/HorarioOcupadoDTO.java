package com.vitorsantos.barbearia_api.dto;

import java.time.LocalDateTime;

/** Intervalo [inicio, fim) já reservado na agenda de um barbeiro. Sem dados de quem reservou. */
public record HorarioOcupadoDTO(LocalDateTime inicio, LocalDateTime fim) {
}
