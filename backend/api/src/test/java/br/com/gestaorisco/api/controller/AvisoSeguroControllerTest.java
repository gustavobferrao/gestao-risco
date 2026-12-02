package br.com.gestaorisco.api.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static br.com.gestaorisco.api.controller.TokenDeTeste.logado;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import br.com.gestaorisco.api.dto.response.AvisoSeguroResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.service.AvisoSeguroService;
import org.springframework.context.annotation.Import;
import br.com.gestaorisco.api.config.SecurityConfig;

@WebMvcTest(AvisoSeguroController.class)
@Import(SecurityConfig.class)
class AvisoSeguroControllerTest {

    @Autowired MockMvcTester mvc;
    @MockitoBean AvisoSeguroService avisoSeguroService;

    private static final AvisoSeguroResponse AVISO = new AvisoSeguroResponse(
            3, "Estou na casa da minha irmã", LocalDateTime.of(2026, 11, 30, 8, 0), 7, "Maria Silva", "24999990101",
            9, "Alto da Serra", "3303906", "Petrópolis", 14, "Risco de deslizamento");

    // morador avisa: 201 com a cidade da área
    @Test
    void avisar_retorna201() {
        when(avisoSeguroService.avisar(any(), eq(7))).thenReturn(AVISO);

        assertThat(mvc.post().uri("/api/avisos-seguro").with(logado(7))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"mensagem":"Estou na casa da minha irmã","areaRiscoId":9,"alertaId":14}
                    """))
            .hasStatus(HttpStatus.CREATED)
            .bodyJson().extractingPath("$.cidade").isEqualTo("Petrópolis");
    }

    // código IBGE inválido: 400, service nem é chamado
    @Test
    void avisar_ibgeInvalido_retorna400() {
        assertThat(mvc.post().uri("/api/avisos-seguro").with(logado(7))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"codigoIbge":"123"}
                    """))
            .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(avisoSeguroService);
    }

    // aviso válido do morador: 200; sem aviso: 204
    @Test
    void meu_comAviso_retorna200_semAviso_retorna204() {
        when(avisoSeguroService.meu(7)).thenReturn(Optional.of(AVISO));
        when(avisoSeguroService.meu(8)).thenReturn(Optional.empty());

        assertThat(mvc.get().uri("/api/avisos-seguro/meu").with(logado(7)))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.id").isEqualTo(3);
        assertThat(mvc.get().uri("/api/avisos-seguro/meu").with(logado(8)))
            .hasStatus(HttpStatus.NO_CONTENT);
    }

    // desfazer: 204; aviso de outra pessoa: 403
    @Test
    void desfazer_dono_204_outro_403() {
        doThrow(new AcessoNegadoException("Só quem avisou pode desfazer o aviso."))
            .when(avisoSeguroService).desfazer(3, 8);

        assertThat(mvc.delete().uri("/api/avisos-seguro/3").with(logado(7)))
            .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/api/avisos-seguro/3").with(logado(8)))
            .hasStatus(HttpStatus.FORBIDDEN);
    }

    // agente: lista da cidade, com a janela de horas repassada
    @Test
    void daCidade_repassaFiltros() {
        when(avisoSeguroService.daCidade("3303906", 12, 1)).thenReturn(List.of(AVISO));

        assertThat(mvc.get().uri("/api/avisos-seguro?ibge=3303906&horas=12").with(logado(1)))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$[0].usuarioNome").isEqualTo("Maria Silva");
    }

    // agente sem cidade: 400
    @Test
    void daCidade_semIbge_retorna400() {
        assertThat(mvc.get().uri("/api/avisos-seguro").with(logado(1)))
            .hasStatus(HttpStatus.BAD_REQUEST);
    }
}
