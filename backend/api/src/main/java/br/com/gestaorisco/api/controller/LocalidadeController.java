package br.com.gestaorisco.api.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse;
import br.com.gestaorisco.api.dto.response.LocalidadeResponse;
import br.com.gestaorisco.api.service.HistoricoCidadeService;
import br.com.gestaorisco.api.service.LocalidadeService;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/localidades")
@RequiredArgsConstructor
public class LocalidadeController {

    private final LocalidadeService localidadeService;
    private final HistoricoCidadeService historicoCidadeService;

    // lista para o filtro de localidade do mapa (ordenada por nome no service).
    // ?atendidas=true devolve só as cidades cobertas pelo SafeZone.
    @GetMapping
    public List<LocalidadeResponse> listar(@RequestParam(required = false) Boolean atendidas) {
        return Boolean.TRUE.equals(atendidas) ? localidadeService.listarAtendidas() : localidadeService.listar();
    }

    // desastres já registrados na cidade (Atlas), por ano e por tipo
    @GetMapping("/{ibge}/historico")
    public HistoricoCidadeResponse historico(
            @PathVariable
            @Pattern(regexp = "\\d{7}", message = "Código IBGE deve ter 7 dígitos")
            String ibge) {
        return historicoCidadeService.historico(ibge);
    }
}
