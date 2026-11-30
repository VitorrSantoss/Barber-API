package com.vitorsantos.barbearia_api.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.vitorsantos.barbearia_api.exception.LimiteTentativasException;

/**
 * Bloqueio contra força bruta: depois de N erros seguidos da mesma chave
 * (um IP, um telefone...), ela fica bloqueada por um tempo. Um acerto zera
 * o contador. O controle é em memória: vale para uma instância da API.
 */
public class LimitadorDeTentativas {

  private record Tentativas(int falhas, Instant bloqueadoAte) {
  }

  private final Clock clock;
  private final int maxTentativas;
  private final Duration bloqueio;
  private final Map<String, Tentativas> tentativas = new ConcurrentHashMap<>();

  public LimitadorDeTentativas(Clock clock, int maxTentativas, Duration bloqueio) {
    this.clock = clock;
    this.maxTentativas = Math.max(1, maxTentativas);
    this.bloqueio = bloqueio;
  }

  /** @throws LimiteTentativasException (429) se a chave está bloqueada */
  public void verificar(String chave) {
    Tentativas atual = tentativas.get(chave);
    if (atual == null || atual.bloqueadoAte() == null) {
      return;
    }
    Instant agora = clock.instant();
    if (atual.bloqueadoAte().isAfter(agora)) {
      long restantes = Math.max(1, Duration.between(agora, atual.bloqueadoAte()).toSeconds() + 1);
      throw new LimiteTentativasException(restantes);
    }
    tentativas.remove(chave, atual); // bloqueio expirou
  }

  public void registrarFalha(String chave) {
    Instant bloqueioAte = clock.instant().plus(bloqueio);
    tentativas.merge(chave, novaFalha(1, bloqueioAte),
        (atual, nova) -> novaFalha(atual.falhas() + 1, bloqueioAte));
    limparExpirados();
  }

  public void registrarSucesso(String chave) {
    tentativas.remove(chave);
  }

  private Tentativas novaFalha(int falhas, Instant bloqueioAte) {
    return falhas >= maxTentativas ? new Tentativas(0, bloqueioAte) : new Tentativas(falhas, null);
  }

  /** Evita que o mapa cresça sem limite com bloqueios antigos. */
  private void limparExpirados() {
    if (tentativas.size() < 10_000) {
      return;
    }
    Instant agora = clock.instant();
    // descarta bloqueios vencidos e contagens parciais (ainda sem bloqueio)
    tentativas.entrySet().removeIf(e -> e.getValue().bloqueadoAte() == null
        || !e.getValue().bloqueadoAte().isAfter(agora));
  }
}
