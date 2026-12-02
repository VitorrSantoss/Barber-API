package com.vitorsantos.barbearia_api.service;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Os mesmos testes de concorrência da fila, num MySQL 8 de verdade: é no
 * MySQL que o SELECT ... FOR UPDATE e o READ_COMMITTED valem em produção,
 * e o comportamento de locks difere do H2.
 *
 * Precisa de Docker; sem ele o teste é pulado (roda sempre no CI).
 */
@Testcontainers(disabledWithoutDocker = true)
class FilaConcorrenciaMySqlTest extends FilaConcorrenciaTest {

  @Container
  @ServiceConnection
  static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
}
