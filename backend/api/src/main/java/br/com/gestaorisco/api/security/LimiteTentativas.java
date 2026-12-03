package br.com.gestaorisco.api.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import br.com.gestaorisco.api.exception.MuitasTentativasException;

/**
 * Conta tentativas erradas por conta (e-mail) em login e na recuperação de senha.
 * Depois de {@value #MAXIMO_FALHAS} erros em {@link #JANELA}, a conta fica bloqueada
 * por {@link #BLOQUEIO}, mesmo que a próxima tentativa esteja certa.
 *
 * Vale para e-mails que não existem também: o bloqueio não revela quem tem conta.
 * Fica em memória (a API roda em uma instância só no Render); reiniciar a API zera.
 * O limite por IP fica no {@link LimiteRequisicoesFilter}.
 */
@Component
public class LimiteTentativas {

    public static final int MAXIMO_FALHAS = 5;
    public static final Duration JANELA = Duration.ofMinutes(15);
    public static final Duration BLOQUEIO = Duration.ofMinutes(15);
    private static final int LIMPAR_ACIMA_DE = 10_000;

    private record Registro(int falhas, Instant inicio, Instant bloqueadoAte) {
    }

    private final Map<String, Registro> registros = new ConcurrentHashMap<>();
    private final Clock relogio;

    @Autowired
    public LimiteTentativas() {
        this(Clock.systemUTC());
    }

    public LimiteTentativas(Clock relogio) {
        this.relogio = relogio;
    }

    /** Lança 429 se a conta está bloqueada agora. */
    public void exigirLiberado(String tipo, String email) {
        Registro r = registros.get(chave(tipo, email));
        Instant agora = relogio.instant();
        if (r != null && r.bloqueadoAte() != null && agora.isBefore(r.bloqueadoAte()))
            throw new MuitasTentativasException(Duration.between(agora, r.bloqueadoAte()).toSeconds() + 1);
    }

    /** Mais um erro. No limite, bloqueia. */
    public void registrarFalha(String tipo, String email) {
        Instant agora = relogio.instant();
        if (registros.size() > LIMPAR_ACIMA_DE)
            limparVencidos(agora);
        registros.compute(chave(tipo, email), (k, r) -> {
            if (r == null || agora.isAfter(r.inicio().plus(JANELA)) || bloqueioVencido(r, agora))
                return new Registro(1, agora, null);
            int falhas = r.falhas() + 1;
            return new Registro(falhas, r.inicio(), falhas >= MAXIMO_FALHAS ? agora.plus(BLOQUEIO) : null);
        });
    }

    /** Acertou: zera a contagem. */
    public void limpar(String tipo, String email) {
        registros.remove(chave(tipo, email));
    }

    private static boolean bloqueioVencido(Registro r, Instant agora) {
        return r.bloqueadoAte() != null && !agora.isBefore(r.bloqueadoAte());
    }

    private void limparVencidos(Instant agora) {
        registros.entrySet().removeIf(e -> {
            Registro r = e.getValue();
            return r.bloqueadoAte() != null ? !agora.isBefore(r.bloqueadoAte()) : agora.isAfter(r.inicio().plus(JANELA));
        });
    }

    private static String chave(String tipo, String email) {
        return tipo + ':' + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }
}
