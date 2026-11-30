package com.vitorsantos.barbearia_api.exception;

import org.springframework.http.HttpStatus;

import com.vitorsantos.barbearia_api.enums.ErrorCode;

/**
 * Usuário autenticado tentando acessar o que não é dele (ex: cliente vendo
 * o agendamento de outro cliente). Sempre resulta em 403.
 */
public class AcessoNegadoException extends BusinessException {

  public AcessoNegadoException(String message, ErrorCode errorCode) {
    super(message, HttpStatus.FORBIDDEN, errorCode);
  }
}
