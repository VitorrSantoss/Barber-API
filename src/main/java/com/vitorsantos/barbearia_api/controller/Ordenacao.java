package com.vitorsantos.barbearia_api.controller;

import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.exception.ValidacaoException;

/** Só deixa ordenar listagens paginadas por campos conhecidos (?sort=campo,asc). */
final class Ordenacao {

  static final Set<String> AGENDAMENTO = Set.of("id", "dataHora", "horaChegada", "statusAgendamento");
  static final Set<String> CLIENTE = Set.of("id", "nome", "dataCadastro", "ultimoLogin");

  private Ordenacao() {
  }

  /** @throws ValidacaoException (400) se algum campo de ordenação não for permitido */
  static Pageable validar(Pageable pageable, Set<String> permitidos) {
    for (Sort.Order ordem : pageable.getSort()) {
      if (!permitidos.contains(ordem.getProperty())) {
        throw new ValidacaoException(
            "Campo de ordenação inválido: %s. Use um destes: %s".formatted(ordem.getProperty(), permitidos),
            ErrorCode.REQUISICAO_INVALIDA);
      }
    }
    return pageable;
  }
}
