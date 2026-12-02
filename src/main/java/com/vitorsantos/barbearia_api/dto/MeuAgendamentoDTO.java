package com.vitorsantos.barbearia_api.dto;

import java.time.LocalDateTime;

import com.vitorsantos.barbearia_api.enums.StatusAgendamento;

/**
 * Agendamento do cliente logado (GET /clientes/me/agendamentos), já com a
 * situação na fila.
 *
 * @param posicao        posição na fila (1 = próximo); só quando AGUARDANDO
 * @param pessoasAFrente só quando AGUARDANDO
 * @param totalNaFila    clientes AGUARDANDO com o mesmo barbeiro; só quando
 *                       AGUARDANDO
 */
public record MeuAgendamentoDTO(
    Long id,
    Long clienteId,
    String nomeCliente,
    Long barbeiroId,
    String nomeBarbeiro,
    Long servicoId,
    String nomeServico,
    LocalDateTime dataHora,
    StatusAgendamento status,
    boolean confirmadoPeloCliente,
    LocalDateTime horaChegada,
    LocalDateTime horaInicioAtendimento,
    LocalDateTime horaFimAtendimento,
    LocalDateTime horaCancelamento,
    Integer posicao,
    Integer pessoasAFrente,
    Integer totalNaFila) {

  public static MeuAgendamentoDTO de(AgendamentoResponseDTO a, PosicaoFilaDTO posicao) {
    boolean naFila = posicao != null && posicao.posicao() != null;
    return new MeuAgendamentoDTO(
        a.id(), a.clienteId(), a.nomeCliente(), a.barbeiroId(), a.nomeBarbeiro(), a.servicoId(),
        a.nomeServico(), a.dataHora(), a.status(), a.confirmadoPeloCliente(), a.horaChegada(),
        a.horaInicioAtendimento(), a.horaFimAtendimento(), a.horaCancelamento(),
        naFila ? posicao.posicao() : null,
        naFila ? posicao.pessoasAFrente() : null,
        naFila ? posicao.totalNaFila() : null);
  }
}
