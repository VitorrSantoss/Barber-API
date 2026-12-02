package com.vitorsantos.barbearia_api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Cliente que chegou na barbearia e entra no fim da fila do barbeiro.
 *
 * @param clienteId obrigatório quando quem chama é o balcão (barbeiro); o
 *                  cliente logado pode omitir (vale o id do token)
 */
public record EntradaFilaRequestDTO(
    Long clienteId,
    @NotNull(message = "O servicoId é obrigatório") Long servicoId) {

  public EntradaFilaRequestDTO comClienteId(Long id) {
    return new EntradaFilaRequestDTO(id, servicoId);
  }
}
