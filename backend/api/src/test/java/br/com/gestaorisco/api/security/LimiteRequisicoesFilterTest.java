package br.com.gestaorisco.api.security;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import br.com.gestaorisco.api.exception.MuitasTentativasException;

class LimiteRequisicoesFilterTest {

    private final LimiteTentativasTest.RelogioManual relogio = new LimiteTentativasTest.RelogioManual();
    private final LimiteRequisicoesFilter filtro = new LimiteRequisicoesFilter(List.of(
        new LimiteRequisicoesFilter.Regra("login", "POST", "/api/auth/login", 3, 60),
        new LimiteRequisicoesFilter.Regra("geral", null, "/api/", 100, 60)), relogio);

    private MockHttpServletResponse chamar(String metodo, String uri, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(metodo, uri);
        req.setRemoteAddr("10.0.0.1");
        if (ip != null)
            req.addHeader("True-Client-IP", ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filtro.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void estourouLimite_retorna429GenericoComRetryAfter() throws Exception {
        for (int i = 0; i < 3; i++)
            assertThat(chamar("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);

        MockHttpServletResponse res = chamar("POST", "/api/auth/login", "1.1.1.1");
        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getHeader("Retry-After")).isNotNull();
        assertThat(res.getContentAsString()).contains(MuitasTentativasException.MENSAGEM);
    }

    @Test
    void cadaIpTemSeuLimite_eOutrasRotasNaoGastam() throws Exception {
        for (int i = 0; i < 3; i++)
            chamar("POST", "/api/auth/login", "1.1.1.1");
        assertThat(chamar("POST", "/api/auth/login", "2.2.2.2").getStatus()).isEqualTo(200);
        assertThat(chamar("GET", "/api/alertas", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    void fichasVoltamComOTempo() throws Exception {
        for (int i = 0; i < 3; i++)
            chamar("POST", "/api/auth/login", "1.1.1.1");
        relogio.avancar(Duration.ofSeconds(21));
        assertThat(chamar("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    // sem o cabeçalho do Cloudflare (local), usa o IP da conexão; X-Forwarded-For é ignorado
    @Test
    void ipDoCliente_ignoraXForwardedFor() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setRemoteAddr("10.0.0.1");
        req.addHeader("X-Forwarded-For", "6.6.6.6");
        assertThat(LimiteRequisicoesFilter.ipDoCliente(req)).isEqualTo("10.0.0.1");
    }

    @Test
    void preflightOptions_naoConta() throws Exception {
        for (int i = 0; i < 10; i++)
            assertThat(chamar("OPTIONS", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
    }
}
