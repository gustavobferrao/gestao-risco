package br.com.gestaorisco.api.integracao.email;

import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException;

/**
 * E-mail transacional pela API HTTP do Brevo (plano gratuito: 300 e-mails/dia,
 * basta verificar o endereço remetente no painel do Brevo).
 *
 * Sem BREVO_API_KEY o envio fica desligado: a API sobe normalmente e só registra
 * no log que um e-mail deixou de ser enviado (nunca o conteúdo, que traz o link).
 */
@Component
public class BrevoEmailClient implements EnvioEmail {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final RestClient http;
    private final String apiKey;
    private final String remetente;
    private final String nomeRemetente;

    public BrevoEmailClient(
            @Value("${app.email.brevo.url:https://api.brevo.com/v3}") String baseUrl,
            @Value("${app.email.brevo.api-key:}") String apiKey,
            @Value("${app.email.remetente:}") String remetente,
            @Value("${app.email.nome-remetente:SafeZone}") String nomeRemetente) {
        HttpClient cliente = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .proxy(ProxySelector.getDefault())
            .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(TIMEOUT);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(fabrica).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.remetente = remetente == null ? "" : remetente.trim();
        this.nomeRemetente = nomeRemetente;
    }

    public boolean configurado() {
        return !apiKey.isEmpty() && !remetente.isEmpty();
    }

    @Override
    public void enviar(String para, String nomeDestinatario, String assunto, String html, String texto) {
        if (!configurado()) {
            log.warn("Envio de e-mail desligado (defina BREVO_API_KEY e EMAIL_REMETENTE): \"{}\" não foi enviado.", assunto);
            return;
        }
        var corpo = new Mensagem(
            new Contato(remetente, nomeRemetente),
            List.of(new Contato(para, nomeDestinatario)),
            assunto, html, texto);
        try {
            http.post().uri("/smtp/email")
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(corpo)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientException e) {
            throw new ServicoExternoIndisponivelException("Não foi possível enviar o e-mail agora.", e);
        }
    }

    record Contato(String email, String name) {
    }

    record Mensagem(Contato sender, List<Contato> to, String subject, String htmlContent, String textContent) {
    }
}
