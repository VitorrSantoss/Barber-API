package com.vitorsantos.barbearia_api.security;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import com.vitorsantos.barbearia_api.enums.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limite de requisições por IP, em janelas de 1 minuto, contra spam e abuso
 * (cadastros em massa, entrar/sair da fila sem parar, força bruta distribuída
 * no login). Três faixas:
 *
 * - acesso: login e cadastro (o mais restrito);
 * - escrita: qualquer POST/PUT/PATCH/DELETE;
 * - geral: todo o resto.
 *
 * Barbeiros autenticados (o balcão) não entram no limite. Roda depois da
 * autenticação, para saber quem é o usuário. O IP vem de getRemoteAddr(),
 * que atrás do proxy já é o IP real (server.forward-headers-strategy=native).
 * O controle é em memória: vale para uma instância da API.
 */
public class LimiteRequisicoesFilter extends OncePerRequestFilter {

  public record Limites(boolean habilitado, int acessoPorMinuto, int escritaPorMinuto, int geralPorMinuto) {
  }

  private record Janela(long minuto, AtomicInteger contador) {
  }

  private final Limites limites;
  private final Clock clock;
  private final RespostaDeErro respostaDeErro;
  private final Map<String, Janela> janelas = new ConcurrentHashMap<>();

  public LimiteRequisicoesFilter(Limites limites, Clock clock, RespostaDeErro respostaDeErro) {
    this.limites = limites;
    this.clock = clock;
    this.respostaDeErro = respostaDeErro;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !limites.habilitado()
        || HttpMethod.OPTIONS.matches(request.getMethod())
        || request.getRequestURI().startsWith("/actuator/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (Usuario.atual().isBarbeiro()) {
      chain.doFilter(request, response);
      return;
    }

    String faixa = faixa(request);
    int limite = switch (faixa) {
      case "acesso" -> limites.acessoPorMinuto();
      case "escrita" -> limites.escritaPorMinuto();
      default -> limites.geralPorMinuto();
    };

    long agoraMs = clock.millis();
    long minuto = agoraMs / 60_000;
    String chave = faixa + "|" + request.getRemoteAddr();
    Janela janela = janelas.compute(chave,
        (k, atual) -> atual == null || atual.minuto() != minuto ? new Janela(minuto, new AtomicInteger()) : atual);

    if (janela.contador().incrementAndGet() > limite) {
      long segundos = Math.max(1, ((minuto + 1) * 60_000 - agoraMs) / 1000);
      response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(segundos));
      respostaDeErro.escrever(request, response, HttpStatus.TOO_MANY_REQUESTS, ErrorCode.MUITAS_REQUISICOES,
          "Muitas requisições em pouco tempo. Tente de novo em %ds.".formatted(segundos));
      return;
    }

    limparJanelasAntigas(minuto);
    chain.doFilter(request, response);
  }

  private static String faixa(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String metodo = request.getMethod();
    if (HttpMethod.POST.matches(metodo)
        && (uri.equals("/barbeiros/login") || uri.equals("/clientes/login") || uri.equals("/clientes/cadastro"))) {
      return "acesso";
    }
    return HttpMethod.GET.matches(metodo) || HttpMethod.HEAD.matches(metodo) ? "geral" : "escrita";
  }

  private void limparJanelasAntigas(long minutoAtual) {
    if (janelas.size() > 10_000) {
      janelas.entrySet().removeIf(e -> e.getValue().minuto() < minutoAtual);
    }
  }
}
