package br.com.gestaorisco.api.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.response.AvisosMeteorologicosResponse;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse;
import br.com.gestaorisco.api.service.PrevisaoService;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;

/** Previsão do tempo e avisos do INMET pelo código IBGE da cidade. Cidade desconhecida -> 404; INMET fora sem cache -> 503. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PrevisaoController {

    private static final String IBGE = "\\d{7}";
    private static final String MENSAGEM_IBGE = "Código IBGE deve ter 7 dígitos";

    private final PrevisaoService previsaoService;

    @GetMapping("/previsao")
    public PrevisaoResponse previsao(@RequestParam @Pattern(regexp = IBGE, message = MENSAGEM_IBGE) String ibge) {
        return previsaoService.previsao(ibge);
    }

    @GetMapping("/avisos-meteorologicos")
    public AvisosMeteorologicosResponse avisos(@RequestParam @Pattern(regexp = IBGE, message = MENSAGEM_IBGE) String ibge) {
        return previsaoService.avisos(ibge);
    }
}
