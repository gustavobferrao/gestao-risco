package br.com.gestaorisco.api.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import br.com.gestaorisco.api.repository.UsuarioRepository;

/**
 * Derruba as sessões antigas depois de uma troca de senha: o token emitido antes
 * de usuario.senha_alterada_em deixa de valer.
 *
 * Para não consultar o banco a cada requisição, guarda a data por {@link #VALIDADE_CACHE}.
 * A troca de senha atualiza o cache na hora ({@link #senhaAlterada}).
 */
@Component
public class SessaoRevogadaValidator implements OAuth2TokenValidator<Jwt> {

    static final Duration VALIDADE_CACHE = Duration.ofSeconds(60);

    private record Entrada(Optional<Instant> alteradaEm, Instant expira) {
    }

    private final UsuarioRepository usuarioRepository;
    private final Clock relogio;
    private final Map<Integer, Entrada> cache = new ConcurrentHashMap<>();

    @Autowired
    public SessaoRevogadaValidator(UsuarioRepository usuarioRepository) {
        this(usuarioRepository, Clock.systemUTC());
    }

    public SessaoRevogadaValidator(UsuarioRepository usuarioRepository, Clock relogio) {
        this.usuarioRepository = usuarioRepository;
        this.relogio = relogio;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Integer id;
        try {
            id = Integer.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            return invalido();
        }
        Instant emitidoEm = jwt.getIssuedAt();
        Optional<Instant> alteradaEm = alteradaEm(id);
        // iat tem precisão de segundos: compara no mesmo nível
        if (alteradaEm.isPresent() && (emitidoEm == null || emitidoEm.isBefore(alteradaEm.get())))
            return invalido();
        return OAuth2TokenValidatorResult.success();
    }

    /** Chamado na troca de senha, para valer já (sem esperar o cache vencer). */
    public void senhaAlterada(Integer usuarioId, LocalDateTime alteradaEmUtc) {
        cache.put(usuarioId, new Entrada(Optional.of(paraInstante(alteradaEmUtc)), relogio.instant().plus(VALIDADE_CACHE)));
    }

    private Optional<Instant> alteradaEm(Integer id) {
        Instant agora = relogio.instant();
        Entrada e = cache.get(id);
        if (e == null || agora.isAfter(e.expira())) {
            if (cache.size() > 10_000)
                cache.entrySet().removeIf(x -> agora.isAfter(x.getValue().expira()));
            LocalDateTime valor = usuarioRepository.buscarSenhaAlteradaEm(id);
            e = new Entrada(Optional.ofNullable(valor).map(SessaoRevogadaValidator::paraInstante), agora.plus(VALIDADE_CACHE));
            cache.put(id, e);
        }
        return e.alteradaEm();
    }

    private static Instant paraInstante(LocalDateTime utc) {
        return utc.toInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    private static OAuth2TokenValidatorResult invalido() {
        return OAuth2TokenValidatorResult.failure(
            new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Sessão encerrada pela troca de senha.", null));
    }
}
