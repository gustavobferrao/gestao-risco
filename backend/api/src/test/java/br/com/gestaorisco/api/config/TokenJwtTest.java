package br.com.gestaorisco.api.config;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.service.TokenService;

/** O token que o login emite é o mesmo que o SecurityConfig aceita nas requisições. */
class TokenJwtTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes-0123456789";

    private final SecurityConfig config = new SecurityConfig();

    private static Usuario agente() {
        Usuario u = new Usuario();
        u.setId(5);
        u.setPerfil(Perfil.AGENTE);
        return u;
    }

    @Test
    void tokenEmitido_eAceitoComSubPerfilEEmissor() {
        SecretKey chave = config.chaveJwt(SEGREDO);
        String token = new TokenService(config.jwtEncoder(chave), 12).emitir(agente());

        Jwt jwt = config.jwtDecoder(chave).decode(token);

        assertThat(jwt.getSubject()).isEqualTo("5");
        assertThat(jwt.getClaimAsString("perfil")).isEqualTo("AGENTE");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(SecurityConfig.EMISSOR);
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    // token assinado com outra chave (forjado) é recusado
    @Test
    void tokenDeOutraChave_eRecusado() {
        SecretKey outra = config.chaveJwt("outro-segredo-qualquer-com-mais-de-32-bytes!!");
        String forjado = new TokenService(config.jwtEncoder(outra), 12).emitir(agente());
        JwtDecoder decoder = config.jwtDecoder(config.chaveJwt(SEGREDO));

        assertThatThrownBy(() -> decoder.decode(forjado)).isInstanceOf(JwtException.class);
    }

    // token vencido há 1 hora (além da tolerância de relógio) é recusado
    @Test
    void tokenVencido_eRecusado() {
        SecretKey chave = config.chaveJwt(SEGREDO);
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(SecurityConfig.EMISSOR).subject("5")
            .issuedAt(agora.minus(Duration.ofHours(13))).expiresAt(agora.minus(Duration.ofHours(1)))
            .build();
        String vencido = config.jwtEncoder(chave)
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();

        assertThatThrownBy(() -> config.jwtDecoder(chave).decode(vencido)).isInstanceOf(JwtException.class);
    }

    // sem JWT_SECRET (ou curto demais) a API nem sobe
    @Test
    void segredoCurtoOuVazio_impedeSubir() {
        assertThatThrownBy(() -> config.chaveJwt("")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.chaveJwt("curto")).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("JWT_SECRET");
    }
}
