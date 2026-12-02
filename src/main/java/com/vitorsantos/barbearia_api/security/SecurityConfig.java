package com.vitorsantos.barbearia_api.security;

import java.time.Clock;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Quem pode chamar o quê. A API é stateless: cada requisição traz o token
 * JWT no header Authorization (Bearer), emitido no login do barbeiro
 * (ROLE_BARBEIRO) ou no login/cadastro do cliente (ROLE_CLIENTE).
 *
 * - Público: login/cadastro, listas de barbeiros e serviços, filas (só com o
 *   primeiro nome dos clientes), horários ocupados, WebSocket e health check.
 * - Cliente: os próprios dados e agendamentos (a checagem de "é dele" fica
 *   nos controllers, via {@link Usuario#exigirAcessoAoCliente}).
 * - Barbeiro: todo o resto (balcão, cadastros, relatórios).
 */
@Configuration
public class SecurityConfig {

  private static final String BARBEIRO = "BARBEIRO";
  private static final String CLIENTE = "CLIENTE";

  @Bean
  public SecurityFilterChain filterChain(
      HttpSecurity http,
      ConversorTokenJwt conversorTokenJwt,
      RespostaDeErro respostaDeErro,
      Clock clock,
      @Value("${app.rate-limit.habilitado:true}") boolean limiteHabilitado,
      @Value("${app.rate-limit.acesso-por-minuto:10}") int acessoPorMinuto,
      @Value("${app.rate-limit.escrita-por-minuto:20}") int escritaPorMinuto,
      @Value("${app.rate-limit.geral-por-minuto:300}") int geralPorMinuto) throws Exception {

    LimiteRequisicoesFilter limiteRequisicoes = new LimiteRequisicoesFilter(
        new LimiteRequisicoesFilter.Limites(limiteHabilitado, acessoPorMinuto, escritaPorMinuto, geralPorMinuto),
        clock, respostaDeErro);

    http
        .csrf(csrf -> csrf.disable()) // sem cookies de sessão: o token vai no header, não há CSRF
        .cors(Customizer.withDefaults())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(basic -> basic.disable())
        .formLogin(form -> form.disable())
        .logout(logout -> logout.disable())
        .oauth2ResourceServer(oauth -> oauth
            .jwt(jwt -> jwt.jwtAuthenticationConverter(conversorTokenJwt))
            .authenticationEntryPoint(respostaDeErro)
            .accessDeniedHandler(respostaDeErro))
        .exceptionHandling(erros -> erros
            .authenticationEntryPoint(respostaDeErro)
            .accessDeniedHandler(respostaDeErro))
        .addFilterAfter(limiteRequisicoes, BearerTokenAuthenticationFilter.class)
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

            // Infraestrutura
            .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
            .requestMatchers("/actuator/**").denyAll()
            // Swagger: só existe fora de produção (desligado no profile prod)
            .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/v3/api-docs.yaml")
            .permitAll()
            .requestMatchers("/ws/**", "/teste-websocket.html", "/error").permitAll()

            // Rotas "me" antes das rotas públicas com {id}, que também casariam com "me"
            .requestMatchers("/barbeiros/me", "/barbeiros/me/**").hasRole(BARBEIRO)
            .requestMatchers("/clientes/me", "/clientes/me/**").hasRole(CLIENTE)

            // Público
            .requestMatchers(HttpMethod.POST, "/barbeiros/login", "/clientes/login", "/clientes/cadastro")
            .permitAll()
            .requestMatchers(HttpMethod.GET,
                "/barbeiros", "/barbeiros/fila", "/barbeiros/{id}", "/barbeiros/{id}/fila",
                "/barbeiros/{id}/horarios-ocupados", "/servicos", "/servicos/{id}")
            .permitAll()

            // Cliente (só o que é dele) ou barbeiro
            .requestMatchers(HttpMethod.POST, "/barbeiros/{id}/fila", "/agendamentos").hasAnyRole(CLIENTE, BARBEIRO)
            .requestMatchers(HttpMethod.GET, "/agendamentos/{id}", "/agendamentos/{id}/posicao")
            .hasAnyRole(CLIENTE, BARBEIRO)
            .requestMatchers(HttpMethod.PATCH, "/agendamentos/{id}/status", "/agendamentos/{id}/confirmar-presenca")
            .hasAnyRole(CLIENTE, BARBEIRO)

            // Balcão: todo o resto
            .anyRequest().hasRole(BARBEIRO));

    return http.build();
  }

  /**
   * Só as origens configuradas em app.cors.allowed-origins (o front) podem
   * chamar a API pelo navegador. Com front e API no mesmo domínio (API em
   * /api), o CORS nem entra em jogo.
   */
  @Bean
  public CorsConfigurationSource corsConfigurationSource(
      @Value("${app.cors.allowed-origins}") List<String> origensPermitidas) {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(origensPermitidas);
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
    config.setExposedHeaders(List.of("Location", "Retry-After"));
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
