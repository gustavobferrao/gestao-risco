package br.com.gestaorisco.api.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.integracao.email.EnvioEmail;
import br.com.gestaorisco.api.model.RedefinicaoSenha;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.RedefinicaoSenhaRepository;
import br.com.gestaorisco.api.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class RecuperacaoSenhaServiceTest {

    @Mock UsuarioRepository usuarioRepository;
    @Mock RedefinicaoSenhaRepository redefinicaoRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EnvioEmail envioEmail;

    RecuperacaoSenhaService service;
    Usuario maria;

    @BeforeEach
    void setUp() {
        service = new RecuperacaoSenhaService(usuarioRepository, redefinicaoRepository, passwordEncoder,
            envioEmail, "https://safezone.vercel.app/", 30, 3, 100);
        maria = new Usuario();
        maria.setId(1);
        maria.setNome("Maria Silva");
        maria.setEmail("maria@email.com");
        maria.setSenhaHash("HASH_ANTIGO");
    }

    // ===================== solicitar =====================

    // conta existe: grava só o hash, vence em 30 min e o e-mail leva o token que bate com o hash
    @Test
    void solicitar_contaExiste_gravaHashEEnviaLink() {
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(maria));

        service.processar("  Maria@Email.com ");

        var pedido = ArgumentCaptor.forClass(RedefinicaoSenha.class);
        verify(redefinicaoRepository).invalidarAbertos(eq(maria), any());
        verify(redefinicaoRepository).save(pedido.capture());
        var texto = ArgumentCaptor.forClass(String.class);
        verify(envioEmail).enviar(eq("maria@email.com"), eq("Maria Silva"), anyString(), anyString(), texto.capture());

        String token = texto.getValue().replaceAll("(?s).*\\?redefinir=([A-Za-z0-9_-]+).*", "$1");
        assertThat(token).hasSize(43);
        assertThat(texto.getValue()).contains("https://safezone.vercel.app/?redefinir=" + token);
        RedefinicaoSenha salvo = pedido.getValue();
        assertThat(salvo.getTokenHash()).isEqualTo(RecuperacaoSenhaService.hash(token)).isNotEqualTo(token);
        assertThat(salvo.getUsadoEm()).isNull();
        assertThat(java.time.Duration.between(salvo.getCriadoEm(), salvo.getExpiraEm())).hasMinutes(30);
    }

    // conta não existe: nada é gravado nem enviado (e não lança erro)
    @Test
    void solicitar_contaNaoExiste_naoFazNada() {
        when(usuarioRepository.findByEmail("ninguem@email.com")).thenReturn(Optional.empty());

        service.processar("ninguem@email.com");

        verifyNoInteractions(redefinicaoRepository, envioEmail);
    }

    // muitos pedidos na última hora: não gera outro link
    @Test
    void solicitar_limitePorUsuario_naoEnvia() {
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(maria));
        when(redefinicaoRepository.countByUsuarioAndCriadoEmAfter(eq(maria), any())).thenReturn(3L);

        service.processar("maria@email.com");

        verify(redefinicaoRepository, never()).save(any());
        verifyNoInteractions(envioEmail);
    }

    // teto geral por hora atingido: não envia
    @Test
    void solicitar_limiteGeral_naoEnvia() {
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(maria));
        when(redefinicaoRepository.countByCriadoEmAfter(any())).thenReturn(100L);

        service.processar("maria@email.com");

        verify(redefinicaoRepository, never()).save(any());
        verifyNoInteractions(envioEmail);
    }

    // nome com HTML não vira marcação no e-mail
    @Test
    void solicitar_nomeComHtml_escapaNoEmail() {
        maria.setNome("<script>x</script>");
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(maria));

        service.processar("maria@email.com");

        var html = ArgumentCaptor.forClass(String.class);
        verify(envioEmail).enviar(any(), any(), any(), html.capture(), any());
        assertThat(html.getValue()).doesNotContain("<script>").contains("&lt;script&gt;");
    }

    // ===================== redefinir =====================

    private RedefinicaoSenha pedido(LocalDateTime expiraEm, LocalDateTime usadoEm) {
        RedefinicaoSenha p = new RedefinicaoSenha();
        p.setUsuario(maria);
        p.setTokenHash(RecuperacaoSenhaService.hash("TOKEN"));
        p.setCriadoEm(LocalDateTime.now().minusMinutes(5));
        p.setExpiraEm(expiraEm);
        p.setUsadoEm(usadoEm);
        return p;
    }

    // link válido: troca a senha (em hash), marca como usado e invalida os outros
    @Test
    void redefinir_linkValido_trocaSenhaEMarcaUsado() {
        RedefinicaoSenha p = pedido(LocalDateTime.now().plusMinutes(25), null);
        when(redefinicaoRepository.findByTokenHash(RecuperacaoSenhaService.hash("TOKEN"))).thenReturn(Optional.of(p));
        when(passwordEncoder.encode("novaSenha123")).thenReturn("HASH_NOVO");

        service.redefinir("TOKEN", "novaSenha123");

        assertThat(maria.getSenhaHash()).isEqualTo("HASH_NOVO");
        assertThat(p.getUsadoEm()).isNotNull();
        verify(usuarioRepository).save(maria);
        verify(redefinicaoRepository).invalidarAbertos(eq(maria), any());
    }

    @Test
    void redefinir_linkVencido_lanca422() {
        RedefinicaoSenha p = pedido(LocalDateTime.now().minusMinutes(1), null);
        when(redefinicaoRepository.findByTokenHash(any())).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.redefinir("TOKEN", "novaSenha123"))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage(RecuperacaoSenhaService.LINK_INVALIDO);
        assertThat(maria.getSenhaHash()).isEqualTo("HASH_ANTIGO");
    }

    @Test
    void redefinir_linkJaUsado_lanca422() {
        RedefinicaoSenha p = pedido(LocalDateTime.now().plusMinutes(25), LocalDateTime.now().minusMinutes(1));
        when(redefinicaoRepository.findByTokenHash(any())).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.redefinir("TOKEN", "novaSenha123"))
            .isInstanceOf(RegraNegocioException.class);
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void redefinir_tokenDesconhecido_lanca422() {
        when(redefinicaoRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redefinir("qualquer", "novaSenha123"))
            .isInstanceOf(RegraNegocioException.class);
        verifyNoInteractions(passwordEncoder);
    }

    // tokens aleatórios: 43 caracteres base64url e diferentes entre si
    @Test
    void novoToken_aleatorioEUrlSafe() {
        String a = RecuperacaoSenhaService.novoToken();
        String b = RecuperacaoSenhaService.novoToken();
        assertThat(a).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(b);
    }
}
