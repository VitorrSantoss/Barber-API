package com.vitorsantos.barbearia_api.dto;

import java.time.LocalDate;
import java.util.List;

/** Relatório de atendimentos entre {@code de} e {@code ate} (inclusive), por barbeiro. */
public record RelatorioAtendimentosDTO(LocalDate de, LocalDate ate, List<RelatorioBarbeiroDTO> barbeiros) {
}
