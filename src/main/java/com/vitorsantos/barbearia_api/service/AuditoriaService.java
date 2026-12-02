package com.vitorsantos.barbearia_api.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vitorsantos.barbearia_api.dto.HistoricoAgendamentoDTO;
import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.models.Agendamento;
import com.vitorsantos.barbearia_api.models.HistoricoAgendamento;
import com.vitorsantos.barbearia_api.repository.HistoricoAgendamentoRepository;
import com.vitorsantos.barbearia_api.security.Usuario;

import lombok.RequiredArgsConstructor;

/**
 * Trilha de auditoria dos agendamentos. O registro entra na MESMA transação
 * da alteração: se a alteração for desfeita, o registro também é.
 */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

  private final HistoricoAgendamentoRepository historicoRepository;

  /**
   * Registra a criação (anterior nulo) ou a mudança de status, com o autor
   * da requisição atual (ou SISTEMA, quando é um job).
   */
  @Transactional
  public void registrar(Agendamento agendamento, StatusAgendamento statusAnterior) {
    Usuario autor = Usuario.autorAtual();
    historicoRepository.save(HistoricoAgendamento.registrar(
        agendamento.getId(), statusAnterior, agendamento.getStatusAgendamento(), autor.tipo(), autor.id()));
  }

  @Transactional(readOnly = true)
  public List<HistoricoAgendamentoDTO> listar(Long agendamentoId) {
    return historicoRepository.findByAgendamentoIdOrderByRegistradoEmAscIdAsc(agendamentoId).stream()
        .map(HistoricoAgendamentoDTO::fromEntity)
        .toList();
  }
}
