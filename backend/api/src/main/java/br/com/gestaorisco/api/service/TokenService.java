package br.com.gestaorisco.api.service;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import br.com.gestaorisco.api.config.SecurityConfig;
import br.com.gestaorisco.api.model.Usuario;

/** Emite o token do SafeZone depois do login (senha ou Google). */
@Service
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final Duration validade;

    public TokenService(JwtEncoder jwtEncoder, @Value("${app.jwt.expiracao-horas:12}") long horas) {
        this.jwtEncoder = jwtEncoder;
        this.validade = Duration.ofHours(horas);
    }

    /** sub = id do usuário; perfil só informa (a regra "só agente" fica no UsuarioService). */
    public String emitir(Usuario usuario) {
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(SecurityConfig.EMISSOR)
            .subject(String.valueOf(usuario.getId()))
            .issuedAt(agora)
            .expiresAt(agora.plus(validade))
            .claim("perfil", usuario.getPerfil().name())
            .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
    }
}
