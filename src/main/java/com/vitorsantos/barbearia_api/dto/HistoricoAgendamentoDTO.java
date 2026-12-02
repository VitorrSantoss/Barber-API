package com.vitorsantos.barbearia_api.dto;

import java.time.LocalDateTime;

import com.vitorsantos.barbearia_api.models.HistoricoAgendamento;

/**
 * Uma linha da trilha de auditoria de um agendamento.
 *
 * @param statusAnterior nulo na criação
 * @param autorTipo      BARBEIRO, CLIENTE ou SISTEMA
 * @param autorId        id do barbeiro/cliente; nulo para SISTEMA
 */
public record HistoricoAgendamentoDTO(
    String statusAnterior,
    String statusNovo,
    String autorTipo,
    Long autorId,
    LocalDateTime registradoEm) {

  public static HistoricoAgendamentoDTO fromEntity(HistoricoAgendamento h) {
    return new HistoricoAgendamentoDTO(
        h.getStatusAnterior(), h.getStatusNovo(), h.getAutorTipo(), h.getAutorId(), h.getRegistradoEm());
  }
}
