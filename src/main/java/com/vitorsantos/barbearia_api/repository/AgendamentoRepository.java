package com.vitorsantos.barbearia_api.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.models.Agendamento;

public interface AgendamentoRepository extends JpaRepository<Agendamento, Long> {

  /**
   * Listagem paginada do balcão. Todo filtro é opcional (nulo = não filtra).
   * O intervalo de datas é [de, ate).
   */
  @EntityGraph(attributePaths = { "cliente", "barbeiro", "servico" })
  @Query(value = """
      SELECT a FROM Agendamento a
      WHERE (:barbeiroId IS NULL OR a.barbeiro.id = :barbeiroId)
        AND (:clienteId IS NULL OR a.cliente.id = :clienteId)
        AND (:status IS NULL OR a.statusAgendamento = :status)
        AND (CAST(:de AS LocalDateTime) IS NULL OR a.dataHora >= :de)
        AND (CAST(:ate AS LocalDateTime) IS NULL OR a.dataHora < :ate)
      """, countQuery = """
      SELECT COUNT(a) FROM Agendamento a
      WHERE (:barbeiroId IS NULL OR a.barbeiro.id = :barbeiroId)
        AND (:clienteId IS NULL OR a.cliente.id = :clienteId)
        AND (:status IS NULL OR a.statusAgendamento = :status)
        AND (CAST(:de AS LocalDateTime) IS NULL OR a.dataHora >= :de)
        AND (CAST(:ate AS LocalDateTime) IS NULL OR a.dataHora < :ate)
      """)
  Page<Agendamento> buscar(
      @Param("barbeiroId") Long barbeiroId,
      @Param("clienteId") Long clienteId,
      @Param("status") StatusAgendamento status,
      @Param("de") LocalDateTime de,
      @Param("ate") LocalDateTime ate,
      Pageable pageable);

  /** Agendamentos de um cliente nos status informados, mais recentes primeiro. */
  @EntityGraph(attributePaths = { "cliente", "barbeiro", "servico" })
  List<Agendamento> findByClienteIdAndStatusAgendamentoInOrderByDataHoraDesc(
      Long clienteId, Collection<StatusAgendamento> status, Pageable pageable);

  /** Agenda do barbeiro: o que está em aberto + o que terminou a partir de um instante (ex: hoje). */
  @EntityGraph(attributePaths = { "cliente", "barbeiro", "servico" })
  @Query("""
      SELECT a FROM Agendamento a
      WHERE a.barbeiro.id = :barbeiroId
        AND (a.statusAgendamento IN :emAberto
             OR a.horaFimAtendimento >= :desde
             OR a.horaCancelamento >= :desde)
      ORDER BY a.dataHora ASC, a.id ASC
      """)
  List<Agendamento> findAgendaDoBarbeiro(
      @Param("barbeiroId") Long barbeiroId,
      @Param("emAberto") Collection<StatusAgendamento> emAberto,
      @Param("desde") LocalDateTime desde);

  /**
   * Horários marcados (AGENDADO) de um barbeiro que começam dentro de
   * [inicio, fim). Base do conflito de horário e dos horários ocupados.
   */
  @EntityGraph(attributePaths = { "servico" })
  @Query("""
      SELECT a FROM Agendamento a
      WHERE a.barbeiro.id = :barbeiroId
        AND a.statusAgendamento = :status
        AND a.dataHora >= :inicio AND a.dataHora < :fim
      ORDER BY a.dataHora ASC
      """)
  List<Agendamento> findMarcadosDoBarbeiroEntre(
      @Param("barbeiroId") Long barbeiroId,
      @Param("status") StatusAgendamento status,
      @Param("inicio") LocalDateTime inicio,
      @Param("fim") LocalDateTime fim);

  long countByClienteIdAndStatusAgendamento(Long clienteId, StatusAgendamento status);

  /** Atendimentos encerrados (finalizados/cancelados) no período, para os relatórios. */
  @EntityGraph(attributePaths = { "barbeiro", "servico" })
  @Query("""
      SELECT a FROM Agendamento a
      WHERE a.statusAgendamento IN :status
        AND a.dataHora >= :de AND a.dataHora < :ate
      """)
  List<Agendamento> findEncerradosNoPeriodo(
      @Param("status") Collection<StatusAgendamento> status,
      @Param("de") LocalDateTime de,
      @Param("ate") LocalDateTime ate);

  @EntityGraph(attributePaths = { "cliente", "barbeiro", "servico" })
  Optional<Agendamento> findComDetalhesById(Long id);

  /**
   * Fila de UM barbeiro (quem está nos status informados), já na ordem de
   * chegada. O desempate por id garante ordem estável mesmo com duas
   * chegadas no mesmo instante.
   */
  @Query("""
      SELECT a FROM Agendamento a
      JOIN FETCH a.cliente
      JOIN FETCH a.barbeiro
      LEFT JOIN FETCH a.servico
      WHERE a.barbeiro.id = :barbeiroId
        AND a.statusAgendamento IN :status
      ORDER BY a.horaChegada ASC, a.id ASC
      """)
  List<Agendamento> findFilaDoBarbeiro(
      @Param("barbeiroId") Long barbeiroId,
      @Param("status") Collection<StatusAgendamento> status);

  /** Mesma fila, para todos os barbeiros ativos de uma vez (uma query só). */
  @Query("""
      SELECT a FROM Agendamento a
      JOIN FETCH a.cliente
      JOIN FETCH a.barbeiro b
      LEFT JOIN FETCH a.servico
      WHERE b.ativo = true
        AND a.statusAgendamento IN :status
      ORDER BY a.horaChegada ASC, a.id ASC
      """)
  List<Agendamento> findFilaDosBarbeirosAtivos(@Param("status") Collection<StatusAgendamento> status);

  /** Quantos clientes AGUARDANDO chegaram antes deste agendamento. */
  @Query("""
      SELECT COUNT(a) FROM Agendamento a
      WHERE a.barbeiro.id = :barbeiroId
        AND a.statusAgendamento = :status
        AND (a.horaChegada < :horaChegada OR (a.horaChegada = :horaChegada AND a.id < :id))
      """)
  long countAFrenteNaFila(
      @Param("barbeiroId") Long barbeiroId,
      @Param("status") StatusAgendamento status,
      @Param("horaChegada") LocalDateTime horaChegada,
      @Param("id") Long id);

  long countByBarbeiroIdAndStatusAgendamento(Long barbeiroId, StatusAgendamento status);

  boolean existsByBarbeiroIdAndStatusAgendamento(Long barbeiroId, StatusAgendamento status);

  long countByBarbeiroIdAndStatusAgendamentoIn(Long barbeiroId, Collection<StatusAgendamento> status);

  boolean existsByClienteIdAndStatusAgendamentoIn(Long clienteId, Collection<StatusAgendamento> status);

  boolean existsByClienteIdAndStatusAgendamentoInAndIdNot(
      Long clienteId, Collection<StatusAgendamento> status, Long id);

  boolean existsByClienteId(Long clienteId);

  /**
   * Usada pelo job automático (AgendamentoAutoStatusJob): IDs de todo
   * agendamento ainda AGENDADO cuja data/hora já chegou ou passou.
   */
  @Query("""
      SELECT a.id FROM Agendamento a
      WHERE a.statusAgendamento = :status AND a.dataHora <= :dataHora
      ORDER BY a.dataHora ASC, a.id ASC
      """)
  List<Long> findIdsByStatusAndDataHoraAte(
      @Param("status") StatusAgendamento status,
      @Param("dataHora") LocalDateTime dataHora);
}
