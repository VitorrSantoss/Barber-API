package com.vitorsantos.barbearia_api.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

/**
 * Horário marcado para o futuro. Todo agendamento nasce com status
 * AGENDADO — por isso não tem campo de status aqui. Para entrar direto na
 * fila (sem horário), use POST /barbeiros/{id}/fila.
 *
 * @param clienteId obrigatório quando quem chama é o balcão (barbeiro); o
 *                  cliente logado pode omitir (vale o id do token)
 */
public record AgendamentoRequestDTO(

    Long clienteId,

    @NotNull(message = "O barbeiroId é obrigatório") Long barbeiroId,

    @NotNull(message = "O servicoId é obrigatório") Long servicoId,

    @NotNull(message = "A dataHora é obrigatória") @Future(message = "A dataHora do agendamento deve ser no futuro") LocalDateTime dataHora

) {

  public AgendamentoRequestDTO comClienteId(Long id) {
    return new AgendamentoRequestDTO(id, barbeiroId, servicoId, dataHora);
  }
}
