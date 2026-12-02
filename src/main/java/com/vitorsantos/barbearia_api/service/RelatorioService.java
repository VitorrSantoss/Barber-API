package com.vitorsantos.barbearia_api.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vitorsantos.barbearia_api.dto.RelatorioAtendimentosDTO;
import com.vitorsantos.barbearia_api.dto.RelatorioBarbeiroDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.exception.ValidacaoException;
import com.vitorsantos.barbearia_api.models.Agendamento;
import com.vitorsantos.barbearia_api.models.Barbeiro;
import com.vitorsantos.barbearia_api.repository.AgendamentoRepository;
import com.vitorsantos.barbearia_api.repository.BarbeiroRepository;

import lombok.RequiredArgsConstructor;

/**
 * Métricas de negócio por barbeiro: atendimentos finalizados e cancelados,
 * tempo médio de espera na fila, tempo médio de atendimento e faturamento
 * estimado. O período considera a data/hora do agendamento.
 */
@Service
@RequiredArgsConstructor
public class RelatorioService {

  static final long MAX_DIAS_PERIODO = 366;

  private final AgendamentoRepository agendamentoRepository;
  private final BarbeiroRepository barbeiroRepository;

  @Transactional(readOnly = true)
  public RelatorioAtendimentosDTO atendimentos(LocalDate de, LocalDate ate) {
    if (ate.isBefore(de) || ChronoUnit.DAYS.between(de, ate) >= MAX_DIAS_PERIODO) {
      throw new ValidacaoException(
          "Período inválido: 'ate' deve ser igual ou posterior a 'de', com no máximo %d dias."
              .formatted(MAX_DIAS_PERIODO),
          ErrorCode.PERIODO_INVALIDO);
    }

    List<Agendamento> encerrados = agendamentoRepository.findEncerradosNoPeriodo(
        List.of(StatusAgendamento.FINALIZADO, StatusAgendamento.CANCELADO),
        de.atStartOfDay(), ate.plusDays(1).atStartOfDay());
    Map<Long, List<Agendamento>> porBarbeiro = encerrados.stream()
        .collect(Collectors.groupingBy(a -> a.getBarbeiro().getId()));

    // todos os barbeiros ativos aparecem (mesmo zerados) + inativos que tiveram movimento
    List<RelatorioBarbeiroDTO> linhas = barbeiroRepository.findAllByOrderByNomeAsc().stream()
        .filter(b -> b.isAtivo() || porBarbeiro.containsKey(b.getId()))
        .map(b -> linha(b, porBarbeiro.getOrDefault(b.getId(), List.of())))
        .toList();

    return new RelatorioAtendimentosDTO(de, ate, linhas);
  }

  private RelatorioBarbeiroDTO linha(Barbeiro barbeiro, List<Agendamento> agendamentos) {
    List<Agendamento> finalizados = agendamentos.stream()
        .filter(a -> a.getStatusAgendamento() == StatusAgendamento.FINALIZADO)
        .toList();
    long cancelados = agendamentos.size() - finalizados.size();

    BigDecimal faturamento = finalizados.stream()
        .filter(a -> a.getServico() != null)
        .map(a -> a.getServico().getPreco())
        .reduce(BigDecimal.ZERO, BigDecimal::add);

    return new RelatorioBarbeiroDTO(
        barbeiro.getId(),
        barbeiro.getNome(),
        finalizados.size(),
        cancelados,
        mediaEmMinutos(finalizados, Agendamento::getHoraChegada, Agendamento::getHoraInicioAtendimento),
        mediaEmMinutos(finalizados, Agendamento::getHoraInicioAtendimento, Agendamento::getHoraFimAtendimento),
        faturamento);
  }

  private static Double mediaEmMinutos(List<Agendamento> agendamentos,
      java.util.function.Function<Agendamento, LocalDateTime> inicio,
      java.util.function.Function<Agendamento, LocalDateTime> fim) {
    OptionalDouble media = agendamentos.stream()
        .filter(a -> inicio.apply(a) != null && fim.apply(a) != null)
        .mapToLong(a -> Duration.between(inicio.apply(a), fim.apply(a)).toSeconds())
        .average();
    return media.isPresent() ? Math.round(media.getAsDouble() / 60.0 * 10) / 10.0 : null;
  }
}
