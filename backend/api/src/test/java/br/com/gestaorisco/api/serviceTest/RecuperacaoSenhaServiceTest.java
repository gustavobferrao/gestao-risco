package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.gestaorisco.api.config.SecurityConfig;
import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.exception.MuitasTentativasException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.PerguntaSeguranca;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.security.LimiteTentativas;
import br.com.gestaorisco.api.security.SessaoRevogadaValidator;
import br.com.gestaorisco.api.service.PerguntaSegurancaService;
import br.com.gestaorisco.api.service.RecuperacaoSenhaService;
import br.com.gestaorisco.api.service.TokenService;

/** Fluxo completo com BCrypt e JWT de verdade; só o banco é simulado. */
class RecuperacaoSenhaServiceTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes-0123456789";
    private static final List<String> CERTAS = List.of("toto", "sao paulo", "feijoada");

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
    private final PerguntaSegurancaService perguntaService = mock(PerguntaSegurancaService.class);
    private final SessaoRevogadaValidator sessaoRevogada = mock(SessaoRevogadaValidator.class);
    private final LimiteTentativas limite = new LimiteTentativas();
    private final SecretKey chave = new javax.crypto.spec.SecretKeySpec(
        SEGREDO.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256");
    private final TokenService tokenService = new TokenService(
        org.springframework.security.oauth2.jwt.NimbusJwtEncoder.withSecretKey(chave)
            .algorithm(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), 12);
    private RecuperacaoSenhaService service;
    private Usuario maria;
    private List<PerguntaSeguranca> perguntas;

    @BeforeEach
    void preparar() {
        service = new RecuperacaoSenhaService(usuarioRepo, perguntaService, encoder, tokenService, limite, sessaoRevogada, chave);
        maria = new Usuario();
        maria.setId(7);
        maria.setEmail("maria@exemplo.com");
        maria.setPerfil(Perfil.CIDADAO);
        maria.setSenhaHash(encoder.encode("senhaAntiga123"));
        perguntas = List.of(pergunta("Cachorro?"), pergunta("Cidade?"), pergunta("Prato?"));
        when(usuarioRepo.findByEmail("maria@exemplo.com")).thenReturn(Optional.of(maria));
        when(usuarioRepo.findById(7)).thenReturn(Optional.of(maria));
        when(perguntaService.doUsuario(7)).thenReturn(perguntas);
        when(perguntaService.conferir(eq(perguntas), any())).thenAnswer(inv -> CERTAS.equals(inv.getArgument(1)));
    }

    private static PerguntaSeguranca pergunta(String texto) {
        PerguntaSeguranca p = new PerguntaSeguranca();
        p.setPergunta(texto);
        return p;
    }

    @Test
    void perguntas_contaComPerguntas_devolveAsDoUsuario() {
        assertThat(service.perguntas("maria@exemplo.com").perguntas()).containsExactly("Cachorro?", "Cidade?", "Prato?");
    }

    // e-mail sem conta: perguntas de fachada, sempre as mesmas para o mesmo e-mail
    @Test
    void perguntas_emailInexistente_devolveFachadaEstavel() {
        var primeira = service.perguntas("ninguem@exemplo.com").perguntas();
        assertThat(primeira).hasSize(3).doesNotHaveDuplicates();
        assertThat(service.perguntas("NINGUEM@exemplo.com ").perguntas()).isEqualTo(primeira);
    }

    @Test
    void conferir_respostasErradas_mensagemGenerica() {
        assertThatThrownBy(() -> service.conferir("maria@exemplo.com", List.of("x", "y", "z")))
            .isInstanceOf(CredenciaisInvalidasException.class)
            .hasMessage("Não foi possível confirmar as respostas. Confira e tente novamente.");
    }

    // e-mail inexistente cai no mesmo erro (não revela quem tem conta)
    @Test
    void conferir_emailInexistente_mesmaMensagem() {
        assertThatThrownBy(() -> service.conferir("ninguem@exemplo.com", CERTAS))
            .isInstanceOf(CredenciaisInvalidasException.class)
            .hasMessage("Não foi possível confirmar as respostas. Confira e tente novamente.");
    }

    @Test
    void conferir_cincoErros_bloqueiaAteComRespostaCerta() {
        for (int i = 0; i < LimiteTentativas.MAXIMO_FALHAS; i++)
            assertThatThrownBy(() -> service.conferir("maria@exemplo.com", List.of("x", "y", "z")))
                .isInstanceOf(CredenciaisInvalidasException.class);

        assertThatThrownBy(() -> service.conferir("maria@exemplo.com", CERTAS))
            .isInstanceOf(MuitasTentativasException.class)
            .hasMessage(MuitasTentativasException.MENSAGEM);
    }

    @Test
    void fluxoCompleto_trocaSenhaEDerrubaSessoes() {
        String comprovante = service.conferir("maria@exemplo.com", CERTAS).tokenRedefinicao();

        service.redefinir(comprovante, "senhaNova123");

        assertThat(encoder.matches("senhaNova123", maria.getSenhaHash())).isTrue();
        assertThat(maria.getSenhaAlteradaEm()).isNotNull();
        verify(usuarioRepo).save(maria);
        verify(sessaoRevogada).senhaAlterada(7, maria.getSenhaAlteradaEm());
    }

    // o comprovante vale uma vez só
    @Test
    void redefinir_comprovanteReusado_recusa() {
        String comprovante = service.conferir("maria@exemplo.com", CERTAS).tokenRedefinicao();
        service.redefinir(comprovante, "senhaNova123");

        assertThatThrownBy(() -> service.redefinir(comprovante, "outraSenha456"))
            .isInstanceOf(CredenciaisInvalidasException.class);
        assertThat(encoder.matches("senhaNova123", maria.getSenhaHash())).isTrue();
    }

    // o token de login não serve como comprovante (e vice-versa: o emissor é outro)
    @Test
    void redefinir_tokenDeLogin_recusa() {
        String tokenLogin = tokenService.emitir(maria);

        assertThatThrownBy(() -> service.redefinir(tokenLogin, "senhaNova123"))
            .isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void comprovante_naoEntraNaApi() {
        String comprovante = service.conferir("maria@exemplo.com", CERTAS).tokenRedefinicao();

        var decoderDaApi = org.springframework.security.oauth2.jwt.NimbusJwtDecoder.withSecretKey(chave)
            .macAlgorithm(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        decoderDaApi.setJwtValidator(org.springframework.security.oauth2.jwt.JwtValidators.createDefaultWithIssuer(SecurityConfig.EMISSOR));
        assertThatThrownBy(() -> decoderDaApi.decode(comprovante))
            .isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
    }

    // mesmas regras do cadastro: 72 bytes no máximo (acento conta 2)
    @Test
    void redefinir_senhaComMaisDe72Bytes_recusa() {
        String comprovante = service.conferir("maria@exemplo.com", CERTAS).tokenRedefinicao();

        assertThatThrownBy(() -> service.redefinir(comprovante, "é".repeat(40)))
            .isInstanceOf(RegraNegocioException.class);
    }
}
