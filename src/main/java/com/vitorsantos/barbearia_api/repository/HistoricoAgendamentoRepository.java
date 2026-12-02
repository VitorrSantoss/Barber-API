package com.vitorsantos.barbearia_api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vitorsantos.barbearia_api.models.HistoricoAgendamento;

public interface HistoricoAgendamentoRepository extends JpaRepository<HistoricoAgendamento, Long> {

  List<HistoricoAgendamento> findByAgendamentoIdOrderByRegistradoEmAscIdAsc(Long agendamentoId);
}
