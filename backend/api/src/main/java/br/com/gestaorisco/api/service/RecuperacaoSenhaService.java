package br.com.gestaorisco.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.integracao.email.EnvioEmail;
import br.com.gestaorisco.api.model.RedefinicaoSenha;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.RedefinicaoSenhaRepository;
import br.com.gestaorisco.api.repository.UsuarioRepository;

/**
 * "Esqueci a senha": envia por e-mail um link de uso único que vence em pouco tempo.
 *
 * - O token tem 256 bits aleatórios (SecureRandom); no banco fica só o SHA-256 dele.
 * - A resposta da API é a mesma exista ou não o e-mail, e o trabalho roda em segundo
 *   plano (@Async), então nem o tempo de resposta revela quem tem conta.
 * - Limites: poucos pedidos por usuário por hora (evita encher a caixa de alguém)
 *   e um teto geral por hora (protege a cota do provedor de e-mail).
 * - Um pedido novo invalida os links anteriores; trocar a senha invalida todos.
 */
@Service
public class RecuperacaoSenhaService {

    private static final Logger log = LoggerFactory.getLogger(RecuperacaoSenhaService.class);
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final int BYTES_TOKEN = 32;

    static final String LINK_INVALIDO = "Este link de redefinição é inválido ou já expirou. Peça um novo.";

    private final UsuarioRepository usuarioRepository;
    private final RedefinicaoSenhaRepository redefinicaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final EnvioEmail envioEmail;
    private final String urlFront;
    private final int validadeMinutos;
    private final int maximoPorUsuarioHora;
    private final int maximoGeralHora;

    public RecuperacaoSenhaService(
            UsuarioRepository usuarioRepository,
            RedefinicaoSenhaRepository redefinicaoRepository,
            PasswordEncoder passwordEncoder,
            EnvioEmail envioEmail,
            @Value("${app.frontend-url}") String urlFront,
            @Value("${app.recuperacao-senha.validade-minutos:30}") int validadeMinutos,
            @Value("${app.recuperacao-senha.maximo-por-usuario-hora:3}") int maximoPorUsuarioHora,
            @Value("${app.recuperacao-senha.maximo-geral-hora:100}") int maximoGeralHora) {
        this.usuarioRepository = usuarioRepository;
        this.redefinicaoRepository = redefinicaoRepository;
        this.passwordEncoder = passwordEncoder;
        this.envioEmail = envioEmail;
        this.urlFront = urlFront.replaceAll("/+$", "");
        this.validadeMinutos = validadeMinutos;
        this.maximoPorUsuarioHora = maximoPorUsuarioHora;
        this.maximoGeralHora = maximoGeralHora;
    }

    /**
     * Gera o link e envia por e-mail, se o e-mail tiver conta e os limites permitirem.
     * Não devolve nada nem lança erro para o cliente: quem chama responde sempre igual.
     */
    @Async
    @Transactional
    public void solicitar(String emailInformado) {
        try {
            processar(emailInformado);
        } catch (RuntimeException e) {
            // não registra o e-mail digitado: só o motivo
            log.warn("Pedido de redefinição de senha não concluído: {}", e.getMessage());
            throw e; // desfaz a transação (o link não fica gravado sem ter sido enviado)
        }
    }

    void processar(String emailInformado) {
        String email = emailInformado.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        if (usuario == null)
            return;

        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime umaHoraAtras = agora.minusHours(1);
        if (redefinicaoRepository.countByUsuarioAndCriadoEmAfter(usuario, umaHoraAtras) >= maximoPorUsuarioHora) {
            log.info("Redefinição de senha: limite por usuário atingido (usuário {}).", usuario.getId());
            return;
        }
        if (redefinicaoRepository.countByCriadoEmAfter(umaHoraAtras) >= maximoGeralHora) {
            log.warn("Redefinição de senha: limite geral de {} pedidos por hora atingido.", maximoGeralHora);
            return;
        }

        redefinicaoRepository.invalidarAbertos(usuario, agora);

        String token = novoToken();
        RedefinicaoSenha pedido = new RedefinicaoSenha();
        pedido.setUsuario(usuario);
        pedido.setTokenHash(hash(token));
        pedido.setCriadoEm(agora);
        pedido.setExpiraEm(agora.plusMinutes(validadeMinutos));
        redefinicaoRepository.save(pedido);

        enviarEmail(usuario, urlFront + "/?redefinir=" + token);
    }

    /** Troca a senha com o token do link. O link vale uma vez só. */
    @Transactional
    public void redefinir(String token, String novaSenha) {
        LocalDateTime agora = LocalDateTime.now();
        RedefinicaoSenha pedido = redefinicaoRepository.findByTokenHash(hash(token.trim()))
            .filter(p -> p.valido(agora))
            .orElseThrow(() -> new RegraNegocioException(LINK_INVALIDO));

        Usuario usuario = pedido.getUsuario();
        usuario.setSenhaHash(passwordEncoder.encode(novaSenha));
        usuarioRepository.save(usuario);

        // este e qualquer outro link aberto do usuário deixam de valer
        pedido.setUsadoEm(agora);
        redefinicaoRepository.invalidarAbertos(usuario, agora);
    }

    private void enviarEmail(Usuario usuario, String link) {
        String nome = primeiroNome(usuario.getNome());
        String nomeHtml = HtmlUtils.htmlEscape(nome);
        String linkHtml = HtmlUtils.htmlEscape(link);

        String html = """
            <div style="font-family:Arial,Helvetica,sans-serif;font-size:16px;color:#1a1a1a;max-width:520px">
              <h2 style="margin:0 0 16px">Redefinir sua senha do SafeZone</h2>
              <p>Olá, %s.</p>
              <p>Recebemos um pedido para redefinir a senha da sua conta. Toque no botão abaixo para criar uma nova senha:</p>
              <p style="margin:24px 0">
                <a href="%s" style="background:#0b5cad;color:#ffffff;padding:14px 24px;border-radius:10px;text-decoration:none;font-weight:bold;display:inline-block">Criar nova senha</a>
              </p>
              <p>O link vale por %d minutos e pode ser usado uma vez só.</p>
              <p>Se você não pediu isso, ignore este e-mail: sua senha continua a mesma.</p>
              <p style="color:#555;font-size:13px;margin-top:24px">Se o botão não funcionar, copie e cole este endereço no navegador:<br>%s</p>
            </div>
            """.formatted(nomeHtml, linkHtml, validadeMinutos, linkHtml);

        String texto = """
            Olá, %s.

            Recebemos um pedido para redefinir a senha da sua conta no SafeZone.
            Abra o link abaixo para criar uma nova senha (vale por %d minutos e pode ser usado uma vez só):

            %s

            Se você não pediu isso, ignore este e-mail: sua senha continua a mesma.
            """.formatted(nome, validadeMinutos, link);

        envioEmail.enviar(usuario.getEmail(), usuario.getNome(), "Redefinir sua senha do SafeZone", html, texto);
    }

    private static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank())
            return "tudo bem";
        return nome.trim().split("\\s+")[0];
    }

    static String novoToken() {
        byte[] bytes = new byte[BYTES_TOKEN];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
