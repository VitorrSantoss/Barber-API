package com.vitorsantos.barbearia_api.controller;

import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.exception.AcessoNegadoException;
import com.vitorsantos.barbearia_api.exception.ValidacaoException;
import com.vitorsantos.barbearia_api.security.Usuario;

/**
 * Regras de "quem age em nome de quem" comuns aos controllers. A permissão
 * por rota (público / cliente / barbeiro) fica no SecurityConfig; aqui fica
 * a checagem que depende do corpo da requisição.
 */
final class ControleDeAcesso {

  private ControleDeAcesso() {
  }

  /**
   * Cliente informado numa requisição de fila/agendamento:
   * - cliente logado: sempre ele mesmo (pode omitir; outro id = 403);
   * - barbeiro (balcão): obrigatório informar.
   */
  static Long clienteDaRequisicao(Long clienteIdInformado) {
    Usuario usuario = Usuario.atual();
    if (usuario.isCliente()) {
      if (clienteIdInformado != null && !clienteIdInformado.equals(usuario.id())) {
        throw new AcessoNegadoException(
            "Você só pode fazer reservas para você mesmo.", ErrorCode.ACESSO_NEGADO);
      }
      return usuario.id();
    }
    if (clienteIdInformado == null) {
      throw new ValidacaoException("O clienteId é obrigatório", ErrorCode.ERRO_VALIDACAO);
    }
    return clienteIdInformado;
  }
}
