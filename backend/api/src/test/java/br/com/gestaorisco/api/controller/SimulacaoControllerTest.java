package br.com.gestaorisco.api.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static br.com.gestaorisco.api.controller.TokenDeTeste.logado;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import br.com.gestaorisco.api.config.SecurityConfig;
import br.com.gestaorisco.api.dto.response.SimulacaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.service.SimulacaoService;

@WebMvcTest(SimulacaoController.class)
@Import(SecurityConfig.class)
class SimulacaoControllerTest {

    @Autowired MockMvcTester mvc;
    @MockitoBean SimulacaoService simulacaoService;

    private static UsuarioResponse visitante(boolean modo) {
        return new UsuarioResponse(7, "Visitante", "visitante@gmail.com", null, Perfil.CIDADAO, null, null, null, modo);
    }

    // configuração: local e ponto da simulação
    @Test
    void configuracao_ativa_retornaLocal() {
        when(simulacaoService.configuracao()).thenReturn(new SimulacaoResponse(true, "Faculdade Teste",
            new BigDecimal("-23.588"), new BigDecimal("-46.682"), "3550308", "São Paulo", "SP"));

        var resposta = assertThat(mvc.get().uri("/api/simulacao").with(logado(7)))
            .hasStatus(HttpStatus.OK)
            .bodyJson();
        resposta.extractingPath("$.ativa").isEqualTo(true);
        resposta.extractingPath("$.local").isEqualTo("Faculdade Teste");
        resposta.extractingPath("$.codigoIbge").isEqualTo("3550308");
    }

    // entrar: 200 com o usuário em modo simulação, para o id do token
    @Test
    void entrar_retornaUsuarioEmModoSimulacao() {
        when(simulacaoService.entrar(7)).thenReturn(visitante(true));

        assertThat(mvc.put().uri("/api/simulacao/participacao").with(logado(7)))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.modoSimulacao").isEqualTo(true);
    }

    // simulação desligada: 422 com a mensagem do service
    @Test
    void entrar_desligada_retorna422() {
        when(simulacaoService.entrar(7)).thenThrow(new RegraNegocioException("A simulação não está acontecendo agora."));

        assertThat(mvc.put().uri("/api/simulacao/participacao").with(logado(7)))
            .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
            .bodyJson().extractingPath("$.detail").isEqualTo("A simulação não está acontecendo agora.");
    }

    // sair: 200 com o modo desligado
    @Test
    void sair_retornaUsuarioForaDaSimulacao() {
        when(simulacaoService.sair(7)).thenReturn(visitante(false));

        assertThat(mvc.delete().uri("/api/simulacao/participacao").with(logado(7)))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.modoSimulacao").isEqualTo(false);
    }

    // tudo exige token
    @Test
    void semToken_retorna401() {
        assertThat(mvc.get().uri("/api/simulacao")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.put().uri("/api/simulacao/participacao")).hasStatus(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(simulacaoService);
    }
}
