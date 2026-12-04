package br.com.gestaorisco.api.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.request.AlterarStatusPedidoRequest;
import br.com.gestaorisco.api.dto.request.ConfirmarChegadaRequest;
import br.com.gestaorisco.api.dto.request.PedidoAjudaRequest;
import br.com.gestaorisco.api.dto.response.AbrigoProximoResponse;
import br.com.gestaorisco.api.dto.response.PedidoAjudaResponse;
import br.com.gestaorisco.api.model.enums.StatusPedido;
import br.com.gestaorisco.api.service.ChegadaAbrigoService;
import br.com.gestaorisco.api.service.PedidoAjudaService;
import br.com.gestaorisco.api.security.UsuarioLogado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/pedidos-ajuda")
@RequiredArgsConstructor
public class PedidoAjudaController {

    private final PedidoAjudaService pedidoAjudaService;
    private final ChegadaAbrigoService chegadaAbrigoService;

    // ---- cidadão ----

    // área é opcional: sem areaRiscoId, o service tenta a mais próxima pelas coordenadas
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoAjudaResponse abrir(@RequestBody @Valid PedidoAjudaRequest req,
                                     @UsuarioLogado Integer usuarioId) {
        return pedidoAjudaService.abrir(req, usuarioId);
    }

    @GetMapping("/meus")
    public List<PedidoAjudaResponse> meus(@UsuarioLogado Integer usuarioId) {
        return pedidoAjudaService.meus(usuarioId);
    }

    // o morador cancela o próprio pedido (ABERTO ou EM_ATENDIMENTO)
    @PatchMapping("/{id}/cancelar")
    public PedidoAjudaResponse cancelar(@PathVariable Integer id,
                                        @UsuarioLogado Integer usuarioId) {
        return pedidoAjudaService.cancelar(id, usuarioId);
    }

    // ---- depois da conclusão: onde o morador está ----

    // o dono do pedido CONCLUIDO responde uma vez: ABRIGO (ocupa uma vaga), LOCAL_SEGURO
    // ou PRECISA_AJUDA (abre um novo pedido ligado a este). Abrigo lotado -> 422.
    @PostMapping("/{id}/chegada")
    public PedidoAjudaResponse confirmarChegada(@PathVariable Integer id,
                                                @RequestBody @Valid ConfirmarChegadaRequest req,
                                                @UsuarioLogado Integer usuarioId) {
        return chegadaAbrigoService.confirmar(id, req, usuarioId);
    }

    // abrigos ativos e com vaga perto do morador (lat/lng do GPS, opcionais) ou do pedido
    @GetMapping("/{id}/abrigos-sugeridos")
    public List<AbrigoProximoResponse> abrigosSugeridos(
            @PathVariable Integer id,
            @RequestParam(required = false)
            @DecimalMin(value = "-90", message = "Latitude deve estar entre -90 e 90")
            @DecimalMax(value = "90", message = "Latitude deve estar entre -90 e 90")
            BigDecimal lat,
            @RequestParam(required = false)
            @DecimalMin(value = "-180", message = "Longitude deve estar entre -180 e 180")
            @DecimalMax(value = "180", message = "Longitude deve estar entre -180 e 180")
            BigDecimal lng,
            @UsuarioLogado Integer usuarioId) {
        return chegadaAbrigoService.sugeridos(id, lat, lng, usuarioId);
    }

    // o morador ou um agente registra que ele saiu do abrigo: a vaga volta
    @PatchMapping("/{id}/saida-abrigo")
    public PedidoAjudaResponse registrarSaidaAbrigo(@PathVariable Integer id,
                                                    @UsuarioLogado Integer usuarioId) {
        return chegadaAbrigoService.registrarSaida(id, usuarioId);
    }

    // ---- agente ----

    // sem status, traz ABERTO e EM_ATENDIMENTO; status inexistente vira 400 pelo GlobalExceptionHandler.
    // ibge (cidade) e areaRiscoId são filtros opcionais.
    @GetMapping
    public List<PedidoAjudaResponse> fila(@RequestParam(required = false) StatusPedido status,
                                          @RequestParam(required = false) String ibge,
                                          @RequestParam(required = false) Integer areaRiscoId,
                                          @UsuarioLogado Integer usuarioId) {
        return pedidoAjudaService.fila(status, ibge, areaRiscoId, usuarioId);
    }

    // transições permitidas (ABERTO -> EM_ATENDIMENTO -> CONCLUIDO, ou CANCELADO) ficam no service
    @PatchMapping("/{id}/status")
    public PedidoAjudaResponse alterarStatus(@PathVariable Integer id,
                                             @RequestBody @Valid AlterarStatusPedidoRequest req,
                                             @UsuarioLogado Integer usuarioId) {
        return pedidoAjudaService.alterarStatus(id, req.status(), usuarioId);
    }
}
