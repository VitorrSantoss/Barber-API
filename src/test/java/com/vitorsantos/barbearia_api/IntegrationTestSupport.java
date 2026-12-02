package com.vitorsantos.barbearia_api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.CharacterEncodingFilter;

import com.jayway.jsonpath.JsonPath;
import com.vitorsantos.barbearia_api.security.Usuario;

/**
 * Base dos testes de integração: contexto Spring completo, H2 em modo MySQL
 * com as migrations reais do Flyway, e banco limpo antes de cada teste.
 * Os testes NÃO são @Transactional de propósito: assim as transações,
 * locks e eventos AFTER_COMMIT funcionam como em produção.
 *
 * Dois clientes HTTP:
 * - {@link #mockMvc}: age como o BALCÃO (um barbeiro autenticado), que pode
 *   tudo. É o usado nos testes de regra de negócio.
 * - {@link #mockMvcPublico}: sem autenticação nenhuma. Usado nos testes de
 *   segurança, com tokens de verdade (Authorization: Bearer ...).
 */
@SpringBootTest
public abstract class IntegrationTestSupport {

  /** Id fictício do barbeiro do balcão (não existe no banco). */
  protected static final long BALCAO_ID = 0;

  private static final AtomicLong SEQUENCIA_TELEFONE = new AtomicLong(10_000_000);

  @Autowired
  private WebApplicationContext contexto;

  @Autowired
  protected JdbcTemplate jdbcTemplate;

  protected MockMvc mockMvc;
  protected MockMvc mockMvcPublico;

  @BeforeEach
  void prepararTeste() {
    jdbcTemplate.execute("DELETE FROM tb_historico_agendamento");
    jdbcTemplate.execute("DELETE FROM tb_agendamentos");
    jdbcTemplate.execute("DELETE FROM tb_clientes");
    jdbcTemplate.execute("DELETE FROM tb_barbeiros");
    jdbcTemplate.execute("DELETE FROM tb_servicos");

    mockMvc = MockMvcBuilders.webAppContextSetup(contexto)
        .addFilters(new CharacterEncodingFilter("UTF-8", true))
        .apply(springSecurity())
        .defaultRequest(get("/").with(comoBarbeiro(BALCAO_ID)))
        .build();
    mockMvcPublico = MockMvcBuilders.webAppContextSetup(contexto)
        .addFilters(new CharacterEncodingFilter("UTF-8", true))
        .apply(springSecurity())
        .build();
  }

  /** Autenticação simulada (sem passar pelo decoder do JWT). */
  protected static RequestPostProcessor comoBarbeiro(long barbeiroId) {
    return jwt().jwt(j -> j.subject(String.valueOf(barbeiroId)).claim(Usuario.CLAIM_TIPO, "BARBEIRO"))
        .authorities(new SimpleGrantedAuthority("ROLE_BARBEIRO"));
  }

  protected static RequestPostProcessor comoCliente(long clienteId) {
    return jwt().jwt(j -> j.subject(String.valueOf(clienteId)).claim(Usuario.CLAIM_TIPO, "CLIENTE"))
        .authorities(new SimpleGrantedAuthority("ROLE_CLIENTE"));
  }

  /** Header de um token real (para os testes que passam pelo decoder do JWT). */
  protected static RequestPostProcessor bearer(String token) {
    return request -> {
      request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
      return request;
    };
  }

  protected static String novoTelefone() {
    return "819" + SEQUENCIA_TELEFONE.incrementAndGet();
  }

  protected long criarCliente(String nome) throws Exception {
    String json = """
        { "nome": "%s", "numero": "%s", "aceitePrivacidade": true }
        """.formatted(nome, novoTelefone());
    return idDe(postJson("/clientes", json).andExpect(status().isCreated()));
  }

  protected long criarBarbeiro(String nome) throws Exception {
    return idDe(postJson("/barbeiros", "{ \"nome\": \"%s\" }".formatted(nome)).andExpect(status().isCreated()));
  }

  protected long criarServico(String nome) throws Exception {
    String json = """
        { "nome": "%s", "descricao": "Serviço de teste", "preco": 40.00, "duracaoMinutos": 30 }
        """.formatted(nome);
    return idDe(postJson("/servicos", json).andExpect(status().isCreated()));
  }

  /** Cadastro pelo celular (público): devolve o token do cliente. */
  protected String cadastrarClienteComPin(String nome, String numero, String pin) throws Exception {
    String json = """
        { "nome": "%s", "numero": "%s", "pin": "%s", "aceitePrivacidade": true }
        """.formatted(nome, numero, pin);
    String corpo = mockMvcPublico.perform(post("/clientes/cadastro")
        .contentType(MediaType.APPLICATION_JSON).content(json))
        .andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    return JsonPath.read(corpo, "$.token");
  }

  /** Login real do barbeiro (precisa ter senha definida): devolve o token. */
  protected String loginBarbeiro(String senha) throws Exception {
    String corpo = mockMvcPublico.perform(post("/barbeiros/login")
        .contentType(MediaType.APPLICATION_JSON).content("{ \"senha\": \"%s\" }".formatted(senha)))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    return JsonPath.read(corpo, "$.token");
  }

  protected ResultActions entrarNaFila(long barbeiroId, long clienteId, long servicoId) throws Exception {
    return postJson("/barbeiros/" + barbeiroId + "/fila",
        "{ \"clienteId\": %d, \"servicoId\": %d }".formatted(clienteId, servicoId));
  }

  protected long entrarNaFilaComSucesso(long barbeiroId, long clienteId, long servicoId) throws Exception {
    return idDe(entrarNaFila(barbeiroId, clienteId, servicoId).andExpect(status().isCreated()));
  }

  protected ResultActions mudarStatus(long agendamentoId, String novoStatus) throws Exception {
    return mockMvc.perform(patch("/agendamentos/" + agendamentoId + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{ \"novoStatus\": \"%s\" }".formatted(novoStatus)));
  }

  protected ResultActions postJson(String url, String json) throws Exception {
    return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  protected static long idDe(ResultActions resultado) throws Exception {
    Number id = JsonPath.read(resultado.andReturn().getResponse().getContentAsString(), "$.id");
    return id.longValue();
  }
}
