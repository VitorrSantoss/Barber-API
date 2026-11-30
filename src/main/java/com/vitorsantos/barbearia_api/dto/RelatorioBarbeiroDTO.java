package com.vitorsantos.barbearia_api.dto;

import java.math.BigDecimal;

/**
 * Números de um barbeiro no período.
 *
 * @param tempoMedioEsperaMinutos      da chegada na fila ao início do atendimento (nulo sem dados)
 * @param tempoMedioAtendimentoMinutos do início ao fim do atendimento (nulo sem dados)
 * @param faturamento                  soma do preço atual dos serviços finalizados
 */
public record RelatorioBarbeiroDTO(
    Long barbeiroId,
    String nomeBarbeiro,
    long finalizados,
    long cancelados,
    Double tempoMedioEsperaMinutos,
    Double tempoMedioAtendimentoMinutos,
    BigDecimal faturamento) {
}
