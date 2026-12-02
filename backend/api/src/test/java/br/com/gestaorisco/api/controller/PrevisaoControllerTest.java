package br.com.gestaorisco.api.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import br.com.gestaorisco.api.dto.response.AvisosMeteorologicosResponse;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException;
import br.com.gestaorisco.api.service.PrevisaoService;
import org.springframework.context.annotation.Import;
import br.com.gestaorisco.api.config.SecurityConfig;

@WebMvcTest(PrevisaoController.class)
@Import(SecurityConfig.class)
class PrevisaoControllerTest {

    @Autowired MockMvcTester mvc;
    @MockitoBean PrevisaoService previsaoService;

    @Test
    void previsao_retorna200() {
        when(previsaoService.previsao("3303906")).thenReturn(new PrevisaoResponse("3303906", "Petrópolis", "RJ",
            List.of(new PrevisaoResponse.Dia(LocalDate.of(2026, 11, 29), "Domingo", "Muitas nuvens", "nublado",
                16, 23, 75, 100, "S", "Fracos", List.of())),
            Instant.parse("2026-11-29T18:00:00Z"), false, "INMET"));

        var json = assertThat(mvc.get().uri("/api/previsao").param("ibge", "3303906")).hasStatus(HttpStatus.OK).bodyJson();
        json.extractingPath("$.cidade").isEqualTo("Petrópolis");
        json.extractingPath("$.dias[0].data").isEqualTo("2026-11-29");
        json.extractingPath("$.dias[0].tempMax").isEqualTo(23);
    }

    @Test
    void previsao_ibgeInvalido_400() {
        assertThat(mvc.get().uri("/api/previsao").param("ibge", "33039")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri("/api/previsao")).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(previsaoService);
    }

    @Test
    void previsao_cidadeDesconhecida_404() {
        when(previsaoService.previsao("9999999")).thenThrow(new RecursoNaoEncontradoException("Cidade não encontrada."));
        assertThat(mvc.get().uri("/api/previsao").param("ibge", "9999999")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void avisos_retorna200() {
        when(previsaoService.avisos("3303906")).thenReturn(new AvisosMeteorologicosResponse("3303906",
            List.of(new AvisosMeteorologicosResponse.Aviso(56536L, "Acumulado de Chuva", "Perigo", "alto",
                LocalDateTime.of(2026, 11, 29, 9, 5), LocalDateTime.of(2026, 11, 30, 9, 0), true, "#FFA500",
                List.of("Risco de alagamentos."), List.of("Evite enfrentar o mau tempo."), null)),
            Instant.parse("2026-11-29T18:00:00Z"), false, "INMET"));

        var json = assertThat(mvc.get().uri("/api/avisos-meteorologicos").param("ibge", "3303906"))
            .hasStatus(HttpStatus.OK).bodyJson();
        json.extractingPath("$.avisos[0].nivel").isEqualTo("alto");
        json.extractingPath("$.avisos[0].inicio").isEqualTo("2026-11-29T09:05:00");
    }

    @Test
    void avisos_inmetFora_503() {
        when(previsaoService.avisos("3303906")).thenThrow(new ServicoExternoIndisponivelException("INMET fora do ar.", null));
        assertThat(mvc.get().uri("/api/avisos-meteorologicos").param("ibge", "3303906"))
            .hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
