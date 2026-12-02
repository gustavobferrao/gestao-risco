package br.com.gestaorisco.api.integracao;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.exception.RegraNegocioException;

/**
 * Confere o ID token que o front recebeu do Google (Google Identity Services):
 * assinatura (chaves públicas do Google), emissor, audiência (o nosso client id),
 * validade e e-mail verificado.
 */
@Component
public class GoogleTokenVerifier {

    private static final String CHAVES_GOOGLE = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> EMISSORES = Set.of("https://accounts.google.com", "accounts.google.com");

    /** Dados da conta Google que o SafeZone usa. */
    public record GoogleUsuario(String sub, String email, String nome) {}

    private final JwtDecoder decoder; // nulo quando o login com Google está desligado

    public GoogleTokenVerifier(@Value("${app.google.client-id:}") String clientId) {
        this.decoder = StringUtils.hasText(clientId) ? criarDecoder(clientId) : null;
    }

    private static JwtDecoder criarDecoder(String clientId) {
        // as chaves só são buscadas no primeiro login, e ficam em cache
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(CHAVES_GOOGLE).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
            new JwtClaimValidator<Object>("iss", iss -> iss != null && EMISSORES.contains(iss.toString())),
            new JwtClaimValidator<Object>("aud", aud -> aud instanceof Collection<?> lista && lista.contains(clientId)),
            new JwtClaimValidator<Object>("email_verified", v -> Boolean.TRUE.equals(v) || "true".equals(v)))));
        return decoder;
    }

    public GoogleUsuario verificar(String idToken) {
        if (decoder == null)
            throw new RegraNegocioException("Login com Google não está configurado nesta API.");

        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw new CredenciaisInvalidasException("Não foi possível confirmar o login com Google. Tente de novo.");
        }

        String email = jwt.getClaimAsString("email");
        if (!StringUtils.hasText(jwt.getSubject()) || !StringUtils.hasText(email))
            throw new CredenciaisInvalidasException("A conta Google não informou o e-mail.");

        return new GoogleUsuario(jwt.getSubject(), email, jwt.getClaimAsString("name"));
    }
}
