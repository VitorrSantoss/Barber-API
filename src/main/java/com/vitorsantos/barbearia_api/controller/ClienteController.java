package com.vitorsantos.barbearia_api.controller;

import java.net.URI;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vitorsantos.barbearia_api.dto.ClienteAutenticadoDTO;
import com.vitorsantos.barbearia_api.dto.ClienteCadastroRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteLoginRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteRequestDTO;
import com.vitorsantos.barbearia_api.dto.ClienteResponseDTO;
import com.vitorsantos.barbearia_api.dto.ErrorResponseDTO;
import com.vitorsantos.barbearia_api.dto.MeuAgendamentoDTO;
import com.vitorsantos.barbearia_api.dto.PaginaDTO;
import com.vitorsantos.barbearia_api.security.Usuario;
import com.vitorsantos.barbearia_api.service.AgendamentoService;
import com.vitorsantos.barbearia_api.service.ClienteService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Clientes", description = "Cadastro, login (telefone + PIN) e dados do cliente")
@RestController
@RequestMapping("/clientes")
@RequiredArgsConstructor
public class ClienteController {

  private final ClienteService clienteService;
  private final AgendamentoService agendamentoService;

  // ───────────────────────────── Acesso do cliente (público) ─────────────

  @Operation(
      summary = "Primeiro acesso do cliente: cadastra e cria o PIN",
      description = "Cria o cliente com um PIN de 4 dígitos e devolve o token. Se o telefone foi cadastrado no "
          + "balcão e ainda não tem PIN, só define o PIN (200). O aceite da política de privacidade é obrigatório.")
  @ApiResponses({
      @ApiResponse(responseCode = "201", description = "Cliente cadastrado"),
      @ApiResponse(responseCode = "200", description = "Cliente do balcão criou o PIN"),
      @ApiResponse(responseCode = "400", description = "Dados inválidos ou política não aceita",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "409", description = "Telefone já tem cadastro com PIN (TELEFONE_DUPLICADO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping("/cadastro")
  public ResponseEntity<ClienteAutenticadoDTO> cadastrar(@RequestBody @Valid ClienteCadastroRequestDTO dto) {
    ClienteService.ResultadoCadastro resultado = clienteService.cadastrarComPin(dto);
    return ResponseEntity.status(resultado.novo() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.autenticado());
  }

  @Operation(
      summary = "Login do cliente com telefone + PIN",
      description = "Erros seguidos bloqueiam por alguns minutos (por IP e por telefone).")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Login feito; devolve o token"),
      @ApiResponse(responseCode = "401", description = "PIN incorreto (PIN_INCORRETO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "404", description = "Telefone sem cadastro (CLIENTE_NAO_ENCONTRADO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "409", description = "Cliente ainda sem PIN (PIN_NAO_DEFINIDO): use /clientes/cadastro",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "429", description = "Muitas tentativas",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping("/login")
  public ClienteAutenticadoDTO login(@RequestBody @Valid ClienteLoginRequestDTO dto, HttpServletRequest request) {
    // getRemoteAddr: atrás do proxy já é o IP real (forward-headers-strategy=native)
    return clienteService.login(dto, request.getRemoteAddr());
  }

  // ───────────────────────────── Cliente logado ─────────────────────────

  @Operation(summary = "Dados do cliente logado", security = @SecurityRequirement(name = "bearer"))
  @GetMapping("/me")
  public ClienteResponseDTO meusDados() {
    return clienteService.buscarPorId(Usuario.atual().id());
  }

  @Operation(
      summary = "Agendamentos do cliente logado",
      description = "Todos os que estão em aberto e os 20 encerrados mais recentes, com a posição na fila.",
      security = @SecurityRequirement(name = "bearer"))
  @GetMapping("/me/agendamentos")
  public List<MeuAgendamentoDTO> meusAgendamentos() {
    return agendamentoService.listarDoCliente(Usuario.atual().id());
  }

  @Operation(
      summary = "O cliente apaga os próprios dados (LGPD)",
      description = "Sem histórico, o cadastro é apagado; com histórico, é anonimizado. Bloqueado com agendamento "
          + "em aberto (cancele antes).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "204", description = "Dados removidos"),
      @ApiResponse(responseCode = "409", description = "Há agendamento em aberto",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @DeleteMapping("/me")
  public ResponseEntity<Void> apagarMeusDados() {
    clienteService.deletarCliente(Usuario.atual().id());
    return ResponseEntity.noContent().build();
  }

  // ───────────────────────────── Balcão (barbeiro) ──────────────────────

  @Operation(summary = "Lista os clientes (paginado)", security = @SecurityRequirement(name = "bearer"))
  @GetMapping
  public PaginaDTO<ClienteResponseDTO> listarClientes(
      @Parameter(description = "Parte do nome") @RequestParam(required = false) String busca,
      @PageableDefault(size = 50, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
    return PaginaDTO.de(clienteService.listarClientes(busca, Ordenacao.validar(pageable, Ordenacao.CLIENTE)));
  }

  @Operation(summary = "Busca um cliente pelo ID", security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Cliente encontrado"),
      @ApiResponse(
          responseCode = "404",
          description = "Cliente não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @GetMapping("/{id}")
  public ClienteResponseDTO buscarCliente(@PathVariable Long id) {
    return clienteService.buscarPorId(id);
  }

  @Operation(
      summary = "Busca um cliente pelo telefone",
      description = "Aceita com ou sem máscara.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Cliente encontrado"),
      @ApiResponse(
          responseCode = "404",
          description = "Nenhum cliente com esse telefone",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @GetMapping("/telefone/{numero}")
  public ClienteResponseDTO buscarClientePorTelefone(@PathVariable String numero) {
    return clienteService.buscarPorTelefone(numero);
  }

  @Operation(
      summary = "Cadastra um cliente no balcão",
      description = "O cliente fica sem PIN e o cria no primeiro acesso pelo celular. O telefone deve ser único "
          + "e o cliente precisa ter aceitado a política de privacidade.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(
          responseCode = "201",
          description = "Cliente cadastrado com sucesso",
          content = @Content(schema = @Schema(implementation = ClienteResponseDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Dados inválidos (ex: nome em branco, telefone fora do formato esperado)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Já existe um cliente cadastrado com esse telefone",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ClienteResponseDTO> cadastrarCliente(@RequestBody @Valid ClienteRequestDTO dto) {
    ClienteResponseDTO clienteCriado = clienteService.cadastrarCliente(dto);
    return ResponseEntity
        .created(URI.create("/clientes/" + clienteCriado.id()))
        .body(clienteCriado);
  }

  @Operation(
      summary = "Apaga o PIN de um cliente (esqueceu o PIN)",
      description = "O cliente cria um novo PIN no próximo acesso pelo celular.",
      security = @SecurityRequirement(name = "bearer"))
  @DeleteMapping("/{id}/pin")
  public ResponseEntity<Void> apagarPin(@PathVariable Long id) {
    clienteService.removerPin(id);
    return ResponseEntity.noContent().build();
  }

  @Operation(
      summary = "Remove um cliente pelo ID",
      description = "Cliente sem histórico é apagado; cliente com histórico de atendimentos é anonimizado "
          + "(o histórico do barbeiro continua íntegro e o telefone fica livre para novo cadastro).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "204", description = "Cliente removido com sucesso"),
      @ApiResponse(
          responseCode = "404",
          description = "Cliente não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Cliente possui agendamento em aberto",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deletarCliente(@PathVariable Long id) {
    clienteService.deletarCliente(id);
    return ResponseEntity.noContent().build();
  }

}
