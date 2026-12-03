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

    // ===================== esqueci a senha =====================

    // resposta 202 com mensagem neutra (não diz se a conta existe), sem token
    @Test
    void esqueciSenha_valido_retorna202ComMensagemNeutra() {
        var resposta = assertThat(mvc.post().uri("/api/auth/esqueci-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"maria@exemplo.com\"}"))
            .hasStatus(HttpStatus.ACCEPTED)
            .bodyJson();
        resposta.extractingPath("$.mensagem").isEqualTo(AuthController.PEDIDO_RECEBIDO);
        verify(recuperacaoSenhaService).solicitar("maria@exemplo.com");
    }

    // e-mail mal formado: 400 e o service nem é chamado
    @Test
    void esqueciSenha_emailInvalido_retorna400() {
        assertThat(mvc.post().uri("/api/auth/esqueci-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nao-e-email\"}"))
            .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(recuperacaoSenhaService);
    }

    // rota pública: funciona sem token
    @Test
    void redefinirSenha_valido_retorna204() {
        assertThat(mvc.post().uri("/api/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"abc\",\"novaSenha\":\"novaSenha123\"}"))
            .hasStatus(HttpStatus.NO_CONTENT);
        verify(recuperacaoSenhaService).redefinir("abc", "novaSenha123");
    }

    @Test
    void redefinirSenha_senhaCurta_retorna400() {
        assertThat(mvc.post().uri("/api/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"abc\",\"novaSenha\":\"curta\"}"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson().extractingPath("$.campos.novaSenha").isEqualTo("Senha deve ter entre 8 e 72 caracteres");
        verifyNoInteractions(recuperacaoSenhaService);
    }

    // link vencido ou já usado: 422 com a mensagem do service
    @Test
    void redefinirSenha_linkInvalido_retorna422() {
        doThrow(new RegraNegocioException("Link inválido")).when(recuperacaoSenhaService).redefinir(any(), any());
        assertThat(mvc.post().uri("/api/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"abc\",\"novaSenha\":\"novaSenha123\"}"))
            .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
            .bodyJson().extractingPath("$.detail").isEqualTo("Link inválido");
    }
}
