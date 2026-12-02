package com.vitorsantos.barbearia_api.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Documentação OpenAPI. O botão "Authorize" do Swagger aceita o token
 * devolvido por POST /barbeiros/login ou POST /clientes/login. O Swagger
 * fica desligado no profile prod.
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(title = "Barbearia API", version = "1.0",
        description = "Fila de atendimento por barbeiro, agendamentos e cadastros. Endpoints marcados com cadeado "
            + "exigem o token (Bearer) do login."),
    security = @SecurityRequirement(name = "bearer"))
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
