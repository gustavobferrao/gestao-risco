package br.com.gestaorisco.api.security;

import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import br.com.gestaorisco.api.exception.MuitasTentativasException;

class LimiteTentativasTest {

    /** Relógio que o teste avança. */
    static final class RelogioManual extends Clock {
        Instant agora = Instant.parse("2026-12-03T12:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
        void avancar(Duration d) { agora = agora.plus(d); }
    }

    private final RelogioManual relogio = new RelogioManual();
    private final LimiteTentativas limite = new LimiteTentativas(relogio);

    @Test
    void quatroErros_aindaLiberado_quintoBloqueia() {
        for (int i = 0; i < 4; i++)
            limite.registrarFalha("login", "a@b.com");
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("login", "a@b.com"));

        limite.registrarFalha("login", "A@B.com "); // mesmo e-mail, outra grafia
        assertThatThrownBy(() -> limite.exigirLiberado("login", "a@b.com"))
            .isInstanceOf(MuitasTentativasException.class);
        // outro e-mail e outro tipo não são afetados
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("login", "c@d.com"));
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("recuperacao", "a@b.com"));
    }

    @Test
    void bloqueio_venceDepoisDoTempo() {
        for (int i = 0; i < 5; i++)
            limite.registrarFalha("login", "a@b.com");
        relogio.avancar(LimiteTentativas.BLOQUEIO.plusSeconds(1));
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("login", "a@b.com"));
    }

    @Test
    void acerto_zeraContagem() {
        for (int i = 0; i < 4; i++)
            limite.registrarFalha("login", "a@b.com");
        limite.limpar("login", "a@b.com");
        limite.registrarFalha("login", "a@b.com");
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("login", "a@b.com"));
    }

    @Test
    void errosEspalhados_foraDaJanela_naoBloqueiam() {
        for (int i = 0; i < 4; i++)
            limite.registrarFalha("login", "a@b.com");
        relogio.avancar(LimiteTentativas.JANELA.plusSeconds(1));
        limite.registrarFalha("login", "a@b.com");
        assertThatNoException().isThrownBy(() -> limite.exigirLiberado("login", "a@b.com"));
    }
}
