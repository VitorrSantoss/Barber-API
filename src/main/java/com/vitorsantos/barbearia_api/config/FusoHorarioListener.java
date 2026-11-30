package com.vitorsantos.barbearia_api.config;

import java.time.ZoneId;
import java.util.TimeZone;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

/**
 * Fixa o fuso horário da JVM em {@code app.timezone} (padrão
 * America/Recife) antes de qualquer bean subir.
 *
 * As datas da aplicação são LocalDateTime (sem fuso): o "agora" dos
 * agendamentos, o @Future e os jobs seguem o relógio da JVM. Hospedagens na
 * nuvem costumam rodar em UTC, o que deslocaria todos os horários em 3h.
 */
public class FusoHorarioListener implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

  @Override
  public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
    String fuso = event.getEnvironment().getProperty("app.timezone", "America/Recife");
    TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(fuso)));
  }
}
