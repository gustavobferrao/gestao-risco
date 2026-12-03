package br.com.gestaorisco.api.service;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.SecretKey;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.config.SecurityConfig;
import br.com.gestaorisco.api.dto.request.RegrasSenha;
import br.com.gestaorisco.api.dto.response.PerguntasRecuperacaoResponse;
import br.com.gestaorisco.api.dto.response.RespostasConferidasResponse;
import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.model.PerguntaSeguranca;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.security.LimiteTentativas;
import br.com.gestaorisco.api.security.SessaoRevogadaValidator;

/**
 * Senha esquecida, em 3 passos, sem e-mail:
 *   1. e-mail -> as 3 perguntas que o usuário escreveu;
 *   2. as 3 respostas -> se todas certas, um comprovante (JWT curto, de uso único);
 *   3. comprovante + senha nova (mesmas regras do cadastro) -> troca a senha e
 *      derruba as sessões abertas.
 *
 * Para não revelar quem tem conta, um e-mail sem conta (ou de conta só Google, ou
 * sem perguntas) recebe perguntas de mentira, sempre as mesmas para aquele e-mail,
 * e as respostas nunca batem. O erro é sempre o mesmo, e há limite de tentativas.
 */
@Service
@Transactional(readOnly = true)
public class RecuperacaoSenhaService {

    public static final Duration VALIDADE_COMPROVANTE = Duration.ofMinutes(10);
    static final String MENSAGEM_RESPOSTAS = "Não foi possível confirmar as respostas. Confira e tente novamente.";
    static final String MENSAGEM_COMPROVANTE = "O prazo para trocar a senha acabou. Responda as perguntas novamente.";
    private static final String TIPO = "recuperacao";

    /** Usadas quando o e-mail não tem perguntas: parecem perguntas que alguém escreveria. */
    private static final List<String> PERGUNTAS_DE_FACHADA = List.of(
        "Qual era o nome do meu primeiro animal de estimação?",
        "Em que rua eu morava quando era criança?",
        "Qual o nome da minha professora favorita?",
        "Qual era o apelido do meu melhor amigo de infância?",
        "Qual foi o primeiro show que eu fui?",
        "Qual a marca do primeiro carro da família?",
        "Qual o nome do meu time do coração na infância?",
        "Qual comida eu mais odiava quando era pequeno?",
        "Em que cidade nasceu meu avô?",
        "Qual era o nome da minha primeira escola?",
        "Qual o primeiro filme que vi no cinema?",
        "Qual o nome do meu primeiro chefe?");

    private final UsuarioRepository usuarioRepository;
    private final PerguntaSegurancaService perguntaService;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LimiteTentativas limiteTentativas;
    private final SessaoRevogadaValidator sessaoRevogada;
    private final SecretKey chave;
    private final JwtDecoder decoderComprovante;
    /** Hash qualquer: o caminho "sem conta" gasta o mesmo tempo de BCrypt que o caminho real. */
    private final String hashDeFachada;

    public RecuperacaoSenhaService(UsuarioRepository usuarioRepository, PerguntaSegurancaService perguntaService,
                                   PasswordEncoder passwordEncoder, TokenService tokenService,
                                   LimiteTentativas limiteTentativas, SessaoRevogadaValidator sessaoRevogada,
                                   SecretKey chaveJwt) {
        this.usuarioRepository = usuarioRepository;
        this.perguntaService = perguntaService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.limiteTentativas = limiteTentativas;
        this.sessaoRevogada = sessaoRevogada;
        this.chave = chaveJwt;
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(chaveJwt).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(SecurityConfig.EMISSOR_RECUPERACAO));
        this.decoderComprovante = decoder;
        this.hashDeFachada = passwordEncoder.encode("resposta-de-fachada");
    }

    /** Passo 1: as perguntas. Nunca diz se o e-mail existe. */
    public PerguntasRecuperacaoResponse perguntas(String email) {
        limiteTentativas.exigirLiberado(TIPO, email);
        List<String> textos = perguntasReais(email)
            .map(ps -> ps.stream().map(PerguntaSeguranca::getPergunta).toList())
            .orElseGet(() -> perguntasDeFachada(email));
        return new PerguntasRecuperacaoResponse(textos);
    }

    /** Passo 2: confere as 3 respostas. Certas: devolve o comprovante para trocar a senha. */
    public RespostasConferidasResponse conferir(String email, List<String> respostas) {
        limiteTentativas.exigirLiberado(TIPO, email);
        Optional<Usuario> usuario = usuarioComSenha(email);
        List<PerguntaSeguranca> perguntas = usuario.map(u -> perguntaService.doUsuario(u.getId())).orElse(List.of());

        boolean certas;
        if (perguntas.size() == PerguntaSegurancaService.QUANTIDADE) {
            certas = perguntaService.conferir(perguntas, respostas);
        } else {
            respostas.forEach(r -> passwordEncoder.matches(PerguntaSegurancaService.normalizar(r), hashDeFachada));
            certas = false;
        }
        if (!certas) {
            limiteTentativas.registrarFalha(TIPO, email);
            throw new CredenciaisInvalidasException(MENSAGEM_RESPOSTAS);
        }
        limiteTentativas.limpar(TIPO, email);
        Usuario u = usuario.orElseThrow();
        String token = tokenService.emitirComprovanteRedefinicao(u, VALIDADE_COMPROVANTE);
        return new RespostasConferidasResponse(token, VALIDADE_COMPROVANTE.toMinutes());
    }

    /** Passo 3: troca a senha. O comprovante vale uma vez: a troca muda senha_alterada_em, e ele deixa de bater. */
    @Transactional
    public void redefinir(String comprovante, String novaSenha) {
        Jwt jwt;
        try {
            jwt = decoderComprovante.decode(comprovante);
        } catch (JwtException e) {
            throw new CredenciaisInvalidasException(MENSAGEM_COMPROVANTE);
        }
        if (!TokenService.USO_REDEFINIR_SENHA.equals(jwt.getClaimAsString(TokenService.CLAIM_USO)))
            throw new CredenciaisInvalidasException(MENSAGEM_COMPROVANTE);

        Usuario usuario = idDoComprovante(jwt)
            .flatMap(usuarioRepository::findById)
            .filter(u -> u.getSenhaHash() != null)
            .filter(u -> Objects.equals(TokenService.marcaSenha(u), jwt.getClaimAsString(TokenService.CLAIM_MARCA_SENHA)))
            .orElseThrow(() -> new CredenciaisInvalidasException(MENSAGEM_COMPROVANTE));

        RegrasSenha.exigirValida(novaSenha);
        // DATETIME não guarda fração: grava já sem ela, para a comparação com o token ser exata
        LocalDateTime agora = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        usuario.setSenhaHash(passwordEncoder.encode(novaSenha));
        usuario.setSenhaAlteradaEm(agora);
        usuarioRepository.save(usuario);
        sessaoRevogada.senhaAlterada(usuario.getId(), agora);
        limiteTentativas.limpar("login", usuario.getEmail());
    }

    private static Optional<Integer> idDoComprovante(Jwt jwt) {
        try {
            return Optional.of(Integer.valueOf(jwt.getSubject()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private Optional<Usuario> usuarioComSenha(String email) {
        return usuarioRepository.findByEmail(email.trim()).filter(u -> u.getSenhaHash() != null);
    }

    private Optional<List<PerguntaSeguranca>> perguntasReais(String email) {
        return usuarioComSenha(email)
            .map(u -> perguntaService.doUsuario(u.getId()))
            .filter(ps -> ps.size() == PerguntaSegurancaService.QUANTIDADE);
    }

    /** 3 perguntas diferentes, escolhidas por um HMAC do e-mail: o mesmo e-mail sempre vê as mesmas. */
    List<String> perguntasDeFachada(String email) {
        byte[] semente = hmac(email.trim().toLowerCase(Locale.ROOT));
        List<String> restantes = new ArrayList<>(PERGUNTAS_DE_FACHADA);
        List<String> escolhidas = new ArrayList<>();
        for (int i = 0; i < PerguntaSegurancaService.QUANTIDADE; i++)
            escolhidas.add(restantes.remove(Byte.toUnsignedInt(semente[i]) % restantes.size()));
        return escolhidas;
    }

    private byte[] hmac(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(chave);
            return mac.doFinal(("fachada:" + texto).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
