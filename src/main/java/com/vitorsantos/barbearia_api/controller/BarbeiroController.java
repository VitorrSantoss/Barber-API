package com.vitorsantos.barbearia_api.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vitorsantos.barbearia_api.dto.AgendamentoResponseDTO;
import com.vitorsantos.barbearia_api.dto.AlterarSenhaRequestDTO;
import com.vitorsantos.barbearia_api.dto.BarbeiroAutenticadoDTO;
import com.vitorsantos.barbearia_api.dto.BarbeiroLoginRequestDTO;
import com.vitorsantos.barbearia_api.dto.BarbeiroRequestDTO;
import com.vitorsantos.barbearia_api.dto.BarbeiroResponseDTO;
import com.vitorsantos.barbearia_api.dto.DefinirSenhaRequestDTO;
import com.vitorsantos.barbearia_api.dto.ErrorResponseDTO;
import com.vitorsantos.barbearia_api.dto.HorarioOcupadoDTO;
import com.vitorsantos.barbearia_api.security.Usuario;
import com.vitorsantos.barbearia_api.service.AgendamentoService;
import com.vitorsantos.barbearia_api.service.BarbeiroAuthService;
import com.vitorsantos.barbearia_api.service.BarbeiroService;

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

@Tag(name = "Barbeiros", description = "Cadastro de barbeiros, login do balcão e agenda")
@RestController
@RequestMapping("/barbeiros")
@RequiredArgsConstructor
public class BarbeiroController {

  private final BarbeiroService barbeiroService;
  private final BarbeiroAuthService barbeiroAuthService;
  private final AgendamentoService agendamentoService;

  @Operation(summary = "Lista os barbeiros cadastrados")
  @ApiResponse(responseCode = "200", description = "Lista retornada com sucesso")
  @GetMapping
  public List<BarbeiroResponseDTO> listarBarbeiros(
      @Parameter(description = "true para listar apenas barbeiros ativos")
      @RequestParam(defaultValue = "false") boolean ativos) {
    return barbeiroService.listarBarbeiros(ativos);
  }

  @Operation(
      summary = "Horários já marcados de um barbeiro num dia",
      description = "Intervalos [inicio, fim) ocupados por horários marcados (AGENDADO), sem dados de quem marcou. "
          + "Use para mostrar só os horários livres.")
  @GetMapping("/{id}/horarios-ocupados")
  public List<HorarioOcupadoDTO> horariosOcupados(
      @PathVariable Long id,
      @Parameter(description = "Dia (yyyy-MM-dd)") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
      LocalDate data) {
    return agendamentoService.horariosOcupados(id, data);
  }

  @Operation(summary = "Dados do barbeiro logado", security = @SecurityRequirement(name = "bearer"))
  @GetMapping("/me")
  public BarbeiroResponseDTO meusDados() {
    return barbeiroService.buscarPorId(Usuario.atual().id());
  }

  @Operation(
      summary = "Agenda do barbeiro logado",
      description = "Tudo que está em aberto (marcados, na fila, em atendimento) + o que foi finalizado ou cancelado "
          + "hoje, em ordem de data/hora.",
      security = @SecurityRequirement(name = "bearer"))
  @GetMapping("/me/agenda")
  public List<AgendamentoResponseDTO> minhaAgenda() {
    return agendamentoService.agendaDoBarbeiro(Usuario.atual().id());
  }

  @Operation(
      summary = "O barbeiro logado troca a própria senha",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "204", description = "Senha trocada"),
      @ApiResponse(responseCode = "401", description = "Senha atual incorreta (SENHA_INCORRETA)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "409", description = "Senha já usada por outro barbeiro (SENHA_EM_USO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PutMapping("/me/senha")
  public ResponseEntity<Void> trocarMinhaSenha(@RequestBody @Valid AlterarSenhaRequestDTO dto,
      HttpServletRequest request) {
    barbeiroAuthService.alterarPropriaSenha(
        Usuario.atual().id(), dto.senhaAtual(), dto.novaSenha(), request.getRemoteAddr());
    return ResponseEntity.noContent().build();
  }

  @Operation(
      summary = "Define ou redefine a senha de um barbeiro",
      description = "Para barbeiro recém-cadastrado ou que esqueceu a senha.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponses({
      @ApiResponse(responseCode = "204", description = "Senha definida"),
      @ApiResponse(responseCode = "404", description = "Barbeiro não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(responseCode = "409", description = "Senha já usada por outro barbeiro (SENHA_EM_USO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PutMapping("/{id}/senha")
  public ResponseEntity<Void> definirSenha(@PathVariable Long id, @RequestBody @Valid DefinirSenhaRequestDTO dto) {
    barbeiroAuthService.redefinirSenha(id, dto.novaSenha());
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "Busca um barbeiro pelo ID")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Barbeiro encontrado"),
      @ApiResponse(
          responseCode = "404",
          description = "Barbeiro não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @GetMapping("/{id}")
  public BarbeiroResponseDTO buscarBarbeiro(@PathVariable Long id) {
    return barbeiroService.buscarPorId(id);
  }

  @Operation(
      summary = "Login do barbeiro pela senha de 6 dígitos",
      description = "A senha é única por barbeiro e identifica quem está entrando. Devolve o token (Bearer) e o "
          + "barbeiro. Depois de várias senhas erradas seguidas o IP fica bloqueado por alguns segundos.")
  @ApiResponses({
      @ApiResponse(
          responseCode = "200",
          description = "Senha correta",
          content = @Content(schema = @Schema(implementation = BarbeiroAutenticadoDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Senha fora do formato (6 dígitos)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "401",
          description = "Senha incorreta",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "429",
          description = "Muitas tentativas incorretas; aguarde o bloqueio terminar",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping("/login")
  public BarbeiroAutenticadoDTO login(@RequestBody @Valid BarbeiroLoginRequestDTO dto, HttpServletRequest request) {
    // getRemoteAddr de propósito: atrás do proxy o Tomcat já o troca pelo IP real (forward-headers-strategy=native,
    // que só confia em proxies da rede interna); ler X-Forwarded-For direto deixaria o cliente forjar o IP.
    return barbeiroAuthService.login(dto.senha(), request.getRemoteAddr());
  }

  @Operation(summary = "Cadastra um novo barbeiro")
  @ApiResponses({
      @ApiResponse(
          responseCode = "201",
          description = "Barbeiro cadastrado com sucesso",
          content = @Content(schema = @Schema(implementation = BarbeiroResponseDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Dados inválidos",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping
  public ResponseEntity<BarbeiroResponseDTO> cadastrarBarbeiro(@RequestBody @Valid BarbeiroRequestDTO dto) {
    BarbeiroResponseDTO barbeiroCriado = barbeiroService.cadastrarBarbeiro(dto);
    return ResponseEntity
        .created(URI.create("/barbeiros/" + barbeiroCriado.id()))
        .body(barbeiroCriado);
  }

  @Operation(
      summary = "Atualiza nome e/ou situação (ativo) de um barbeiro",
      description = "Omitir \"ativo\" mantém a situação atual. Desativar exige que não haja agendamentos em aberto.")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Barbeiro atualizado"),
      @ApiResponse(
          responseCode = "400",
          description = "Dados inválidos",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "404",
          description = "Barbeiro não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Barbeiro possui agendamentos em aberto",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PutMapping("/{id}")
  public BarbeiroResponseDTO atualizarBarbeiro(@PathVariable Long id, @RequestBody @Valid BarbeiroRequestDTO dto) {
    return barbeiroService.atualizarBarbeiro(id, dto);
  }

  @Operation(
      summary = "Remove (desativa) um barbeiro",
      description = "Exclusão lógica: o barbeiro fica inativo e o histórico de atendimentos é preservado.")
  @ApiResponses({
      @ApiResponse(responseCode = "204", description = "Barbeiro desativado com sucesso"),
      @ApiResponse(
          responseCode = "404",
          description = "Barbeiro não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Barbeiro possui agendamentos em aberto",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deletarBarbeiro(@PathVariable Long id) {
    barbeiroService.desativarBarbeiro(id);
    return ResponseEntity.noContent().build();
  }

}
