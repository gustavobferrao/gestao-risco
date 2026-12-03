package br.com.gestaorisco.api.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import br.com.gestaorisco.api.dto.response.SessaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.service.AuthService;
import br.com.gestaorisco.api.service.RecuperacaoSenhaService;
import br.com.gestaorisco.api.dto.response.PerguntasRecuperacaoResponse;
import br.com.gestaorisco.api.dto.response.RespostasConferidasResponse;
import br.com.gestaorisco.api.exception.MuitasTentativasException;
import java.util.List;
import org.springframework.context.annotation.Import;
import br.com.gestaorisco.api.config.SecurityConfig;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired MockMvcTester mvc;
    @MockitoBean AuthService authService;
    @MockitoBean RecuperacaoSenhaService recuperacaoSenhaService;

    private static final String CADASTRO_VALIDO = """
            {"nome":"Maria Silva","cpf":"52998224725","telefone":"11987654321",
             "email":"maria@exemplo.com","senha":"senhaForte123"}
            """;

    private static final String LOGIN_VALIDO = """
            {"email":"maria@exemplo.com","senha":"senhaForte123"}
            """;

    private static final UsuarioResponse CIDADAO = new UsuarioResponse(
            7, "Maria Silva", "maria@exemplo.com", "11987654321", Perfil.CIDADAO, null, null, null, false);

    private static final SessaoResponse SESSAO = new SessaoResponse("token.de.teste", CIDADAO);

    // 1) cadastro: caminho feliz, 201 com o token e o perfil CIDADAO
    @Test
    void cadastrar_valido_retorna201() {
        when(authService.cadastrar(any())).thenReturn(SESSAO);

        var resposta = assertThat(mvc.post().uri("/api/auth/cadastro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CADASTRO_VALIDO))
            .hasStatus(HttpStatus.CREATED)
            .bodyJson();
        resposta.extractingPath("$.token").isEqualTo("token.de.teste");
        resposta.extractingPath("$.usuario.id").isEqualTo(7);
        resposta.extractingPath("$.usuario.perfil").isEqualTo("CIDADAO");
    }

    // 2) validação do DTO: CPF com dígito verificador errado, service nem é chamado
    @Test
    void cadastrar_cpfInvalido_retorna400() {
        assertThat(mvc.post().uri("/api/auth/cadastro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CADASTRO_VALIDO.replace("52998224725", "12345678900")))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.cpf").isEqualTo("CPF inválido");

        verifyNoInteractions(authService);
    }

    // 3) senha curta: 400 com a mensagem do @Size
    @Test
    void cadastrar_senhaCurta_retorna400() {
        assertThat(mvc.post().uri("/api/auth/cadastro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CADASTRO_VALIDO.replace("senhaForte123", "123")))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.senha").isEqualTo("Senha deve ter entre 8 e 72 caracteres");

        verifyNoInteractions(authService);
    }

    // 4) regra de negócio do service (e-mail duplicado) vira 422
    @Test
    void cadastrar_emailDuplicado_retorna422() {
        when(authService.cadastrar(any())).thenThrow(new RegraNegocioException("E-mail já cadastrado"));

        assertThat(mvc.post().uri("/api/auth/cadastro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CADASTRO_VALIDO))
            .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
            .bodyJson().extractingPath("$.detail").isEqualTo("E-mail já cadastrado");
    }

    // 5) login: caminho feliz, 200 com o token e os dados do usuário
    @Test
    void login_valido_retorna200() {
        when(authService.login(any())).thenReturn(SESSAO);

        var resposta = assertThat(mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(LOGIN_VALIDO))
            .hasStatus(HttpStatus.OK)
            .bodyJson();
        resposta.extractingPath("$.token").isEqualTo("token.de.teste");
        resposta.extractingPath("$.usuario.email").isEqualTo("maria@exemplo.com");
    }

    // 6) credenciais erradas viram 401 pelo GlobalExceptionHandler
    @Test
    void login_credenciaisInvalidas_retorna401() {
        when(authService.login(any())).thenThrow(new CredenciaisInvalidasException("E-mail ou senha inválidos"));

        assertThat(mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(LOGIN_VALIDO))
            .hasStatus(HttpStatus.UNAUTHORIZED)
            .bodyJson().extractingPath("$.detail").isEqualTo("E-mail ou senha inválidos");
    }

    // 7) login sem senha: 400, service nem é chamado
    @Test
    void login_semSenha_retorna400() {
        assertThat(mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"maria@exemplo.com"}
                    """))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.senha").isEqualTo("Senha é obrigatória");

        verifyNoInteractions(authService);
    }

    // 8) Google: rota pública, 200 com o token
    @Test
    void google_valido_retorna200() {
        when(authService.entrarComGoogle("id.token.google")).thenReturn(SESSAO);

        assertThat(mvc.post().uri("/api/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"idToken":"id.token.google"}
                    """))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.token").isEqualTo("token.de.teste");
    }

    // 9) Google sem idToken: 400, service nem é chamado
    @Test
    void google_semIdToken_retorna400() {
        assertThat(mvc.post().uri("/api/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.idToken").isEqualTo("idToken é obrigatório");

        verifyNoInteractions(authService);
    }

    // 10) ID token recusado pelo Google: 401
    @Test
    void google_tokenInvalido_retorna401() {
        when(authService.entrarComGoogle(any()))
            .thenThrow(new CredenciaisInvalidasException("Não foi possível confirmar o login com Google. Tente de novo."));

        assertThat(mvc.post().uri("/api/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"idToken":"falso"}
                    """))
            .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // ===================== senha esquecida =====================

    @Test
    void recuperacao_perguntas_retorna200ComAsTres() {
        when(recuperacaoSenhaService.perguntas("maria@exemplo.com"))
            .thenReturn(new PerguntasRecuperacaoResponse(List.of("P1?", "P2?", "P3?")));

        assertThat(mvc.post().uri("/api/auth/recuperacao/perguntas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"maria@exemplo.com\"}"))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.perguntas.length()").isEqualTo(3);
    }

    @Test
    void recuperacao_respostasErradas_retorna401Generico() {
        when(recuperacaoSenhaService.conferir(any(), any()))
            .thenThrow(new CredenciaisInvalidasException("Não foi possível confirmar as respostas. Confira e tente novamente."));

        assertThat(mvc.post().uri("/api/auth/recuperacao/respostas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"maria@exemplo.com\",\"respostas\":[\"a\",\"b\",\"c\"]}"))
            .hasStatus(HttpStatus.UNAUTHORIZED)
            .bodyJson().extractingPath("$.detail")
            .isEqualTo("Não foi possível confirmar as respostas. Confira e tente novamente.");
    }

    @Test
    void recuperacao_respostasCertas_retornaComprovante() {
        when(recuperacaoSenhaService.conferir(any(), any())).thenReturn(new RespostasConferidasResponse("comprovante", 10));

        assertThat(mvc.post().uri("/api/auth/recuperacao/respostas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"maria@exemplo.com\",\"respostas\":[\"a\",\"b\",\"c\"]}"))
            .hasStatus(HttpStatus.OK)
            .bodyJson().extractingPath("$.tokenRedefinicao").isEqualTo("comprovante");
    }

    // menos de 3 respostas: 400 sem chamar o service
    @Test
    void recuperacao_duasRespostas_retorna400() {
        assertThat(mvc.post().uri("/api/auth/recuperacao/respostas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"maria@exemplo.com\",\"respostas\":[\"a\",\"b\"]}"))
            .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(recuperacaoSenhaService);
    }

    // a senha nova segue as mesmas regras do cadastro
    @Test
    void recuperacao_senhaNovaCurta_retorna400() {
        assertThat(mvc.post().uri("/api/auth/recuperacao/senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tokenRedefinicao\":\"x\",\"novaSenha\":\"123\"}"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.novaSenha").isEqualTo("Senha deve ter entre 8 e 72 caracteres");
        verifyNoInteractions(recuperacaoSenhaService);
    }

    @Test
    void recuperacao_senhaNovaValida_retorna204() {
        assertThat(mvc.post().uri("/api/auth/recuperacao/senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tokenRedefinicao\":\"x\",\"novaSenha\":\"senhaNova123\"}"))
            .hasStatus(HttpStatus.NO_CONTENT);
        verify(recuperacaoSenhaService).redefinir("x", "senhaNova123");
    }

    // conta bloqueada por tentativas: 429 genérico com Retry-After
    @Test
    void login_bloqueado_retorna429Generico() {
        when(authService.login(any())).thenThrow(new MuitasTentativasException(120));

        var resposta = assertThat(mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(LOGIN_VALIDO));
        resposta.hasStatus(HttpStatus.TOO_MANY_REQUESTS).hasHeader("Retry-After", "120");
        resposta.bodyJson().extractingPath("$.detail").isEqualTo(MuitasTentativasException.MENSAGEM);
    }
}
