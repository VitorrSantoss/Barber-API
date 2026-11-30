package com.vitorsantos.barbearia_api.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Página de resultados. Parâmetros de entrada: page (0 = primeira), size
 * (padrão 50, máximo 200) e sort (ex: sort=dataHora,desc).
 */
public record PaginaDTO<T>(
    List<T> conteudo,
    int pagina,
    int tamanho,
    long totalElementos,
    int totalPaginas) {

  public static <T> PaginaDTO<T> de(Page<T> page) {
    return new PaginaDTO<>(
        page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
  }
}
