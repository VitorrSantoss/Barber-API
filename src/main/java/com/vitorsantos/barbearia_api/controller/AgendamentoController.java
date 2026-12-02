package com.vitorsantos.barbearia_api.controller;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vitorsantos.barbearia_api.dto.AgendamentoRequestDTO;
import com.vitorsantos.barbearia_api.dto.AgendamentoResponseDTO;
import com.vitorsantos.barbearia_api.dto.AtualizarStatusAgendamentoDTO;
import com.vitorsantos.barbearia_api.dto.ErrorResponseDTO;
import com.vitorsantos.barbearia_api.dto.HistoricoAgendamentoDTO;
import com.vitorsantos.barbearia_api.dto.PaginaDTO;
import com.vitorsantos.barbearia_api.dto.PosicaoFilaDTO;
import com.vitorsantos.barbearia_api.enums.ErrorCode;
import com.vitorsantos.barbearia_api.enums.StatusAgendamento;
import com.vitorsantos.barbearia_api.exception.AcessoNegadoException;
import com.vitorsantos.barbearia_api.security.Usuario;
import com.vitorsantos.barbearia_api.service.AgendamentoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Agendamentos (horário marcado ou entrada na fila) e controle de status.
 * Fluxo: AGENDADO -> AGUARDANDO -> EM_ATENDIMENTO -> FINALIZADO, com
 * CANCELADO a partir de AGENDADO ou AGUARDANDO.
 */
@Tag(name = "Agendamentos", description = "Cadastro de agendamentos e controle de status (fila)")
@RestController
@RequestMapping("/agendamentos")
@RequiredArgsConstructor
public class AgendamentoController {

  private final AgendamentoService agendamentoService;

  @Operation(
      summary = "Lista os agendamentos (paginado, mais recentes primeiro)",
      description = "Só para o balcão. Filtros opcionais; o intervalo de datas é [de, ate).")
  @ApiResponse(responseCode = "200", description = "Página retornada com sucesso")
  @GetMapping
  public PaginaDTO<AgendamentoResponseDTO> listarAgendamentos(
      @RequestParam(required = false) Long barbeiroId,
      @RequestParam(required = false) Long clienteId,
      @RequestParam(required = false) StatusAgendamento status,
      @Parameter(description = "Início (yyyy-MM-ddTHH:mm:ss), inclusive")
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime de,
      @Parameter(description = "Fim (yyyy-MM-ddTHH:mm:ss), exclusive")
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime ate,
      @PageableDefault(size = 50, sort = "dataHora", direction = Sort.Direction.DESC) Pageable pageable) {
    return PaginaDTO.de(agendamentoService.listarAgendamentos(barbeiroId, clienteId, status, de, ate,
        Ordenacao.validar(pageable, Ordenacao.AGENDAMENTO)));
  }

  @Operation(summary = "Busca um agendamento pelo ID")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Agendamento encontrado"),
      @ApiResponse(
          responseCode = "404",
          description = "Agendamento não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @GetMapping("/{id}")
  public AgendamentoResponseDTO buscarAgendamento(@PathVariable Long id) {
    return buscarComPermissao(id);
  }

  @Operation(
      summary = "Consulta a posição do agendamento na fila do barbeiro",
      description = "Posição 1 = próximo a ser atendido. Posição e pessoasAFrente vêm nulas quando o "
          + "agendamento não está AGUARDANDO (ex: já em atendimento ou finalizado).")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "Posição retornada"),
      @ApiResponse(
          responseCode = "404",
          description = "Agendamento não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @GetMapping("/{id}/posicao")
  public PosicaoFilaDTO consultarPosicao(@PathVariable Long id) {
    buscarComPermissao(id);
    return agendamentoService.consultarPosicao(id);
  }

  @Operation(
      summary = "Trilha de auditoria do agendamento",
      description = "Quem criou e quem mudou o status, e quando. Só para o balcão.")
  @GetMapping("/{id}/historico")
  public List<HistoricoAgendamentoDTO> historico(@PathVariable Long id) {
    return agendamentoService.historico(id);
  }

  @Operation(
      summary = "Cria um agendamento com horário marcado",
      description = "O agendamento nasce AGENDADO e entra sozinho na fila (AGUARDANDO) quando a data/hora "
          + "chega. Para entrar na fila na hora, use POST /barbeiros/{id}/fila.")
  @ApiResponses({
      @ApiResponse(
          responseCode = "201",
          description = "Agendamento criado com sucesso",
          content = @Content(schema = @Schema(implementation = AgendamentoResponseDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Dados inválidos",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "404",
          description = "Cliente, barbeiro ou serviço não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Barbeiro ou serviço inativo, horário ocupado (HORARIO_INDISPONIVEL) ou limite de "
              + "horários marcados do cliente (LIMITE_AGENDAMENTOS)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PostMapping
  public ResponseEntity<AgendamentoResponseDTO> cadastrarAgendamento(
      @RequestBody @Valid AgendamentoRequestDTO dto) {
    Long clienteId = ControleDeAcesso.clienteDaRequisicao(dto.clienteId());
    AgendamentoResponseDTO agendamentoCriado = agendamentoService.cadastrarAgendamento(dto.comClienteId(clienteId));
    return ResponseEntity
        .created(URI.create("/agendamentos/" + agendamentoCriado.id()))
        .body(agendamentoCriado);
  }

  @Operation(
      summary = "Atualiza o status de um agendamento",
      description = "Ex: { \"novoStatus\": \"FINALIZADO\" } para concluir o atendimento, ou "
          + "{ \"novoStatus\": \"CANCELADO\" } para tirar o cliente da fila. Iniciar atendimento "
          + "(EM_ATENDIMENTO) só é permitido para o primeiro da fila e com o barbeiro livre. O cliente logado "
          + "só pode CANCELAR os próprios agendamentos.")
  @ApiResponses({
      @ApiResponse(
          responseCode = "200",
          description = "Status atualizado com sucesso",
          content = @Content(schema = @Schema(implementation = AgendamentoResponseDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Transição de status inválida (ex: FINALIZADO -> AGUARDANDO)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "404",
          description = "Agendamento não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "409",
          description = "Regra da fila violada (fora da ordem, barbeiro ocupado, cliente já na fila...)",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PatchMapping("/{id}/status")
  public AgendamentoResponseDTO atualizarStatus(
      @PathVariable Long id,
      @RequestBody @Valid AtualizarStatusAgendamentoDTO dto) {
    if (Usuario.atual().isCliente()) {
      if (dto.novoStatus() != StatusAgendamento.CANCELADO) {
        throw new AcessoNegadoException(
            "O cliente só pode cancelar o próprio agendamento.", ErrorCode.ACESSO_NEGADO);
      }
      buscarComPermissao(id);
    }
    return agendamentoService.atualizarStatus(id, dto.novoStatus());
  }

  @Operation(
      summary = "Cliente confirma presença antes do dia do agendamento",
      description = "Não muda o status do agendamento — só marca um selo que a fila "
          + "exibe pro barbeiro, indicando que esse cliente confirmou que vai comparecer.")
  @ApiResponses({
      @ApiResponse(
          responseCode = "200",
          description = "Presença confirmada com sucesso",
          content = @Content(schema = @Schema(implementation = AgendamentoResponseDTO.class))),
      @ApiResponse(
          responseCode = "400",
          description = "Agendamento já FINALIZADO ou CANCELADO, não pode ser confirmado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
      @ApiResponse(
          responseCode = "404",
          description = "Agendamento não encontrado",
          content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
  })
  @PatchMapping("/{id}/confirmar-presenca")
  public AgendamentoResponseDTO confirmarPresenca(@PathVariable Long id) {
    buscarComPermissao(id);
    return agendamentoService.confirmarPresenca(id);
  }

  /** Barbeiro vê qualquer agendamento; cliente só os próprios (403). */
  private AgendamentoResponseDTO buscarComPermissao(Long id) {
    AgendamentoResponseDTO agendamento = agendamentoService.buscarPorId(id);
    Usuario.atual().exigirAcessoAoCliente(agendamento.clienteId());
    return agendamento;
  }

}
