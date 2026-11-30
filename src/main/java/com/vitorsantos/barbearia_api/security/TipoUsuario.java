package com.vitorsantos.barbearia_api.security;

/**
 * Quem está fazendo a requisição (ou a alteração, na trilha de auditoria).
 *
 * BARBEIRO e CLIENTE vêm do token JWT; SISTEMA são os jobs agendados;
 * ANONIMO é quem chamou um endpoint público sem token.
 */
public enum TipoUsuario {
  BARBEIRO,
  CLIENTE,
  SISTEMA,
  ANONIMO
}
