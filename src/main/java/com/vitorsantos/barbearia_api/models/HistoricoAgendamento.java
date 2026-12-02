package com.vitorsantos.barbearia_api.models;

import java.time.LocalDateTime;

import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.security.TipoUsuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Trilha de auditoria: uma linha por criação ou mudança de status de um
 * agendamento, com quem fez (barbeiro, cliente ou o próprio sistema) e
 * quando. Só é inserida, nunca alterada.
 *
 * Os status ficam como texto (e não enum mapeado) para a tabela continuar
 * legível mesmo se o enum mudar no futuro.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "tb_historico_agendamento")
public class HistoricoAgendamento {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  private Long id;

  @Column(name = "agendamento_id", nullable = false)
  private Long agendamentoId;

  /** Nulo na criação do agendamento. */
  @Column(name = "status_anterior", length = 20)
  private String statusAnterior;

  @Column(name = "status_novo", nullable = false, length = 20)
  private String statusNovo;

  @Column(name = "autor_tipo", nullable = false, length = 20)
  private String autorTipo;

  /** Nulo quando o autor é o SISTEMA. */
  @Column(name = "autor_id")
  private Long autorId;

  @Column(name = "registrado_em", nullable = false)
  private LocalDateTime registradoEm;

  public static HistoricoAgendamento registrar(Long agendamentoId, StatusAgendamento anterior,
      StatusAgendamento novo, TipoUsuario autorTipo, Long autorId) {
    HistoricoAgendamento historico = new HistoricoAgendamento();
    historico.agendamentoId = agendamentoId;
    historico.statusAnterior = anterior == null ? null : anterior.name();
    historico.statusNovo = novo.name();
    historico.autorTipo = autorTipo.name();
    historico.autorId = autorId;
    historico.registradoEm = LocalDateTime.now();
    return historico;
  }
}
