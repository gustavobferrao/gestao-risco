package br.com.gestaorisco.api.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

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

    public static final String CLAIM_USO = "uso";
    public static final String USO_REDEFINIR_SENHA = "redefinir-senha";
    /** Marca da senha atual no comprovante: depois da troca, o comprovante não bate mais. */
    public static final String CLAIM_MARCA_SENHA = "ms";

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

    /**
     * Comprovante de que as respostas de segurança estavam certas. Emissor diferente
     * do token de login, então não serve para entrar na API; vale poucos minutos e uma vez só.
     */
    public String emitirComprovanteRedefinicao(Usuario usuario, Duration validade) {
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(SecurityConfig.EMISSOR_RECUPERACAO)
            .subject(String.valueOf(usuario.getId()))
            .issuedAt(agora)
            .expiresAt(agora.plus(validade))
            .claim(CLAIM_USO, USO_REDEFINIR_SENHA)
            .claim(CLAIM_MARCA_SENHA, marcaSenha(usuario))
            .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
    }

    /** Muda a cada troca de senha (0 enquanto nunca trocou). */
    public static String marcaSenha(Usuario usuario) {
        return usuario.getSenhaAlteradaEm() == null ? "0"
            : String.valueOf(usuario.getSenhaAlteradaEm().toEpochSecond(ZoneOffset.UTC));
    }
}
