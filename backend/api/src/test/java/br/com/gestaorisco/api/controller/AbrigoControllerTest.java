package br.com.gestaorisco.api.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static br.com.gestaorisco.api.controller.TokenDeTeste.logado;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import br.com.gestaorisco.api.dto.response.AbrigoProximoResponse;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.TipoAbrigo;
import br.com.gestaorisco.api.service.AbrigoService;
import org.springframework.context.annotation.Import;
import br.com.gestaorisco.api.config.SecurityConfig;

@WebMvcTest(AbrigoController.class)
@Import(SecurityConfig.class)
class AbrigoControllerTest {

    @Autowired MockMvcTester mvc;
    @MockitoBean AbrigoService abrigoService;

    private static final AbrigoProximoResponse ABRIGO = new AbrigoProximoResponse(
            2, "Ginásio Municipal", "(11) 3333-0000", "Rua das Flores, 100", "Centro", "01000-000",
            200, 45, new BigDecimal("-23.550500"), new BigDecimal("-46.633300"), 1.2,
            SituacaoAbrigo.ATIVO, TipoAbrigo.ABRIGO, null);

    // 1) caminho feliz: coordenadas repassadas e limite ausente chega como null
    @Test
    void proximos_valido_retorna200() {
        when(abrigoService.proximos(-23.55, -46.63, null)).thenReturn(List.of(ABRIGO));

        var resposta = assertThat(mvc.get().uri("/api/abrigos/proximos?lat=-23.55&lng=-46.63"))
            .hasStatus(HttpStatus.OK)
            .bodyJson();
        resposta.extractingPath("$[0].id").isEqualTo(2);
        resposta.extractingPath("$[0].distanciaKm").isEqualTo(1.2);
    }

    // 2) limite informado é repassado ao service (quem aplica o teto é o service)
    @Test
    void proximos_comLimite_repassaParaService() {
        when(abrigoService.proximos(anyDouble(), anyDouble(), eq(3))).thenReturn(List.of(ABRIGO));

        assertThat(mvc.get().uri("/api/abrigos/proximos?lat=-23.55&lng=-46.63&limite=3"))
            .hasStatus(HttpStatus.OK);

        verify(abrigoService).proximos(-23.55, -46.63, 3);
    }

    // 3) parâmetro obrigatório ausente: 400 e o service nem é chamado
    @Test
    void proximos_semLat_retorna400() {
        assertThat(mvc.get().uri("/api/abrigos/proximos?lng=-46.63"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.detail").isEqualTo("Parâmetro obrigatório ausente: lat");

        verifyNoInteractions(abrigoService);
    }

    // 4) coordenada fora da faixa WGS84: 400 com a mensagem da validação
    @Test
    void proximos_latForaDaFaixa_retorna400() {
        assertThat(mvc.get().uri("/api/abrigos/proximos?lat=95&lng=-46.63"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.erros[0]").isEqualTo("Latitude deve estar entre -90 e 90");

        verifyNoInteractions(abrigoService);
    }

    // 5) valor não numérico: 400 por conversão de tipo
    @Test
    void proximos_lngNaoNumerica_retorna400() {
        assertThat(mvc.get().uri("/api/abrigos/proximos?lat=-23.55&lng=abc"))
            .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(abrigoService);
    }

    // ===================== GET /api/abrigos?ibge= =====================

    @Test
    void daCidade_repassaIbgeSituacaoELimite() {
        when(abrigoService.daCidade("3303906", SituacaoAbrigo.CANDIDATO, 50)).thenReturn(List.of(ABRIGO));

        assertThat(mvc.get().uri("/api/abrigos?ibge=3303906&situacao=CANDIDATO&limite=50"))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$[0].situacao").isEqualTo("ATIVO");
    }

    @Test
    void daCidade_ibgeInvalido_retorna400() {
        assertThat(mvc.get().uri("/api/abrigos?ibge=123")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void daCidade_situacaoInvalida_retorna400() {
        assertThat(mvc.get().uri("/api/abrigos?ibge=3303906&situacao=XYZ")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    // ===================== PUT /api/abrigos/{id}/operacao =====================

    @Test
    void salvarOperacao_valido_retorna200() {
        when(abrigoService.salvarOperacao(eq(2), any(), eq(10))).thenReturn(ABRIGO);

        assertThat(mvc.put().uri("/api/abrigos/2/operacao")
                .with(logado(10))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"capacidadeTotal\":200,\"vagasDisponiveis\":45,\"telefone\":\"1133330000\"}"))
            .hasStatus(HttpStatus.OK);
    }

    @Test
    void salvarOperacao_telefoneInvalido_retorna400() {
        assertThat(mvc.put().uri("/api/abrigos/2/operacao")
                .with(logado(10))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"capacidadeTotal\":200,\"vagasDisponiveis\":45,\"telefone\":\"123\"}"))
            .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(abrigoService);
    }
}
