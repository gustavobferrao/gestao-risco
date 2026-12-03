package br.com.gestaorisco.api.integracao.email;

/**
 * Envio de e-mail transacional. A implementação usa API HTTP, não SMTP:
 * o plano gratuito do Render bloqueia as portas SMTP de saída.
 */
public interface EnvioEmail {

    /**
     * @throws br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException
     *         quando o provedor não aceita o envio
     */
    void enviar(String para, String nomeDestinatario, String assunto, String html, String texto);
}
