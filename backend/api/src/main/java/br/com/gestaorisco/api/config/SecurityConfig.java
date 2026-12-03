package br.com.gestaorisco.api.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import br.com.gestaorisco.api.security.LimiteRequisicoesFilter;
import br.com.gestaorisco.api.security.SessaoRevogadaValidator;

/**
 * Autenticação da API: toda rota que depende de "quem é o usuário" exige o
 * token do SafeZone (JWT assinado pela própria API) no cabeçalho
 * Authorization: Bearer. O id do usuário vem do token (claim sub), nunca de
 * um cabeçalho que o cliente possa forjar.
 *
 * Sem cookie de sessão: front (Vercel) e API (Render) ficam em domínios
 * diferentes, e vários navegadores bloqueiam cookies entre domínios.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Emissor (claim iss) do token do SafeZone. */
    public static final String EMISSOR = "safezone";

    /**
     * Emissor do comprovante de "respostas certas" da senha esquecida. Diferente do
     * EMISSOR, então esse comprovante nunca serve para entrar na API.
     */
    public static final String EMISSOR_RECUPERACAO = "safezone-recuperacao";

    private static final int TAMANHO_MINIMO_SEGREDO = 32;

    /** Leitura pública: o app mostra alertas, mapa e previsão antes do login. */
    private static final String[] GET_PUBLICOS = {
        "/api/alertas",
        "/api/abrigos", "/api/abrigos/proximos",
        "/api/areas-risco/**",
        "/api/localidades/**",
        "/api/eventos-climaticos",
        "/api/previsao", "/api/avisos-meteorologicos",
        "/api/cep/**",
    };

    private static final String[] DOCUMENTACAO = { "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**" };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Value("${app.limite-requisicoes.geral-por-minuto:120}") int geralPorMinuto) throws Exception {
        http
            // limite por IP logo depois do CORS: o 429 sai com os cabeçalhos de CORS
            .addFilterAfter(new LimiteRequisicoesFilter(
                LimiteRequisicoesFilter.regrasPadrao(geralPorMinuto), Clock.systemUTC()), CorsFilter.class)
            // CSRF protege sessão por cookie; aqui o token vai no cabeçalho
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(rotas -> rotas
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, GET_PUBLICOS).permitAll()
                .requestMatchers(DOCUMENTACAO).permitAll()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(rs -> rs
                .jwt(Customizer.withDefaults())
                .authenticationEntryPoint(naoAutenticado()))
            .exceptionHandling(e -> e.authenticationEntryPoint(naoAutenticado()));
        return http.build();
    }

    /** 401 no mesmo formato (ProblemDetail) dos demais erros da API. */
    private static AuthenticationEntryPoint naoAutenticado() {
        return (request, response, ex) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                {"type":"about:blank","title":"Unauthorized","status":401,\
                "detail":"Sessão inválida ou expirada. Entre novamente."}""");
        };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origens) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origens.stream().map(String::trim).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fonte = new UrlBasedCorsConfigurationSource();
        fonte.registerCorsConfiguration("/**", cors);
        return fonte;
    }

    @Bean
    SecretKey chaveJwt(@Value("${app.jwt.secret}") String segredo) {
        if (segredo == null || segredo.getBytes(StandardCharsets.UTF_8).length < TAMANHO_MINIMO_SEGREDO) {
            throw new IllegalStateException(
                "Defina JWT_SECRET com pelo menos " + TAMANHO_MINIMO_SEGREDO + " bytes (ex.: openssl rand -base64 48).");
        }
        return new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Assina o token do SafeZone (usado no login). */
    @Bean
    JwtEncoder jwtEncoder(SecretKey chaveJwt) {
        return NimbusJwtEncoder.withSecretKey(chaveJwt).algorithm(MacAlgorithm.HS256).build();
    }

    /**
     * Confere assinatura, validade e emissor do token em cada requisição, e se ele
     * não foi emitido antes da última troca de senha (sessões antigas caem).
     * Nos testes de controller (@WebMvcTest) o validador de sessão não existe e fica de fora.
     */
    @Bean
    JwtDecoder jwtDecoder(SecretKey chaveJwt, ObjectProvider<SessaoRevogadaValidator> sessaoRevogada) {
        return jwtDecoder(chaveJwt, sessaoRevogada.getIfAvailable());
    }

    /** Sem o validador de sessão (testes). */
    JwtDecoder jwtDecoder(SecretKey chaveJwt) {
        return jwtDecoder(chaveJwt, (SessaoRevogadaValidator) null);
    }

    private static JwtDecoder jwtDecoder(SecretKey chaveJwt, SessaoRevogadaValidator sessaoRevogada) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(chaveJwt).macAlgorithm(MacAlgorithm.HS256).build();
        List<OAuth2TokenValidator<Jwt>> validadores = new ArrayList<>();
        validadores.add(JwtValidators.createDefaultWithIssuer(EMISSOR));
        if (sessaoRevogada != null)
            validadores.add(sessaoRevogada);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validadores));
        return decoder;
    }
}
