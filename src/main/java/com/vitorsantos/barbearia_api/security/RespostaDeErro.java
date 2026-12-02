package com.vitorsantos.barbearia_api.security;

import java.io.IOException;
import java.time.LocalDateTime;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.vitorsantos.barbearia_api.dto.ErrorResponseDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * Erros que acontecem nos filtros (antes de chegar a um controller) e por
 * isso não passam pelo GlobalExceptionHandler: 401, 403 e 429. Saem no
 * mesmo formato ErrorResponseDTO do resto da API.
 */
@Component
@RequiredArgsConstructor
public class RespostaDeErro implements AuthenticationEntryPoint, AccessDeniedHandler {

  private final ObjectMapper objectMapper;

  /** 401: sem token, token inválido/expirado ou usuário desativado. */
  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response,
      AuthenticationException authException) throws IOException {
    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    escrever(request, response, HttpStatus.UNAUTHORIZED, ErrorCode.NAO_AUTENTICADO,
        "É preciso entrar para acessar este recurso (token ausente, inválido ou expirado).");
  }

  /** 403: autenticado, mas sem permissão (ex: cliente num endpoint do balcão). */
  @Override
  public void handle(HttpServletRequest request, HttpServletResponse response,
      AccessDeniedException accessDeniedException) throws IOException {
    escrever(request, response, HttpStatus.FORBIDDEN, ErrorCode.ACESSO_NEGADO,
        "Você não tem permissão para acessar este recurso.");
  }

  public void escrever(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
      ErrorCode codigo, String mensagem) throws IOException {
    ErrorResponseDTO corpo = ErrorResponseDTO.builder()
        .timestamp(LocalDateTime.now())
        .status(status.value())
        .erro(status.getReasonPhrase())
        .codigo(codigo)
        .mensagem(mensagem)
        .path(request.getRequestURI())
        .build();
    response.setStatus(status.value());
    response.setCharacterEncoding("UTF-8");
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(response.getOutputStream(), corpo);
  }
}
