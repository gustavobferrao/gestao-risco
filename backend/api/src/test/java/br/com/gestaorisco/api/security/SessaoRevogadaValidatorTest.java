package br.com.gestaorisco.api.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import br.com.gestaorisco.api.repository.UsuarioRepository;

class SessaoRevogadaValidatorTest {

    private final UsuarioRepository repo = mock(UsuarioRepository.class);
    private final SessaoRevogadaValidator validador = new SessaoRevogadaValidator(repo);

    private static Jwt token(String sub, Instant emitidoEm) {
        return Jwt.withTokenValue("t").header("alg", "HS256").subject(sub)
            .issuedAt(emitidoEm).expiresAt(emitidoEm.plusSeconds(3600)).build();
    }

    @Test
    void semTrocaDeSenha_valido() {
        assertThat(validador.validate(token("1", Instant.now())).hasErrors()).isFalse();
    }

    @Test
    void tokenAnteriorATroca_invalido_posterior_valido() {
        LocalDateTime troca = LocalDateTime.of(2026, 12, 3, 12, 0, 0);
        when(repo.buscarSenhaAlteradaEm(1)).thenReturn(troca);
        Instant instanteTroca = troca.toInstant(ZoneOffset.UTC);

        assertThat(validador.validate(token("1", instanteTroca.minusSeconds(60))).hasErrors()).isTrue();
        assertThat(validador.validate(token("1", instanteTroca)).hasErrors()).isFalse();
        assertThat(validador.validate(token("1", instanteTroca.plusSeconds(5))).hasErrors()).isFalse();
    }

    // a troca vale na hora, sem esperar o cache vencer
    @Test
    void senhaAlterada_atualizaCacheNaHora() {
        Instant antes = Instant.now().minusSeconds(120);
        assertThat(validador.validate(token("2", antes)).hasErrors()).isFalse(); // guarda "nunca trocou"

        validador.senhaAlterada(2, LocalDateTime.now(ZoneOffset.UTC));

        assertThat(validador.validate(token("2", antes)).hasErrors()).isTrue();
    }
}
