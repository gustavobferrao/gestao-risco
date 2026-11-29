package br.com.gestaorisco.api.integracao;

import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException;

/**
 * API do INMET usada pelo próprio portal (apiprevmet3), aberta e sem token.
 * Não tem documentação pública: o formato foi conferido em 29/11/2026 e pode mudar.
 */
@Component
public class InmetClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final ParameterizedTypeReference<Map<String, Map<String, Map<String, Object>>>> TIPO_PREVISAO =
        new ParameterizedTypeReference<>() { };

    private final RestClient http;

    public InmetClient(@Value("${app.inmet.url:https://apiprevmet3.inmet.gov.br}") String baseUrl) {
        HttpClient cliente = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .proxy(ProxySelector.getDefault())
            .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(TIMEOUT);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(fabrica).build();
    }

    /**
     * Previsão de 5 dias do município, como o INMET devolve: data "dd/MM/yyyy" ->
     * campos do dia, ou "manha"/"tarde"/"noite" -> campos do período (nos 2 primeiros dias).
     * Município sem previsão vem com os dias vazios.
     */
    public Map<String, Map<String, Object>> previsao(String codigoIbge) {
        Map<String, Map<String, Map<String, Object>>> corpo;
        try {
            corpo = http.get().uri("/previsao/{ibge}", codigoIbge).retrieve().body(TIPO_PREVISAO);
        } catch (RestClientException e) {
            throw new ServicoExternoIndisponivelException("Não foi possível consultar a previsão do INMET agora.", e);
        }
        return corpo == null ? Map.of() : corpo.getOrDefault(codigoIbge, Map.of());
    }

    /** Avisos meteorológicos de todo o Brasil: os de hoje e os já emitidos para os próximos dias. */
    public AvisosAtivos avisosAtivos() {
        try {
            AvisosAtivos r = http.get().uri("/avisos/ativos").retrieve().body(AvisosAtivos.class);
            return r == null ? new AvisosAtivos(List.of(), List.of()) : r;
        } catch (RestClientException e) {
            throw new ServicoExternoIndisponivelException("Não foi possível consultar os avisos do INMET agora.", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AvisosAtivos(List<AvisoInmet> hoje, List<AvisoInmet> futuro) {
    }

    /**
     * Um aviso. {@code inicio}/{@code fim} vêm como "yyyy-MM-dd HH:mm" no horário de Brasília,
     * {@code geocodes} é a lista de códigos IBGE separada por vírgula e {@code poligono} é GeoJSON em texto.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AvisoInmet(Long id, String descricao, String severidade, String inicio, String fim,
                             String geocodes, String poligono, String aviso_cor, Boolean encerrado,
                             List<String> riscos, List<String> instrucoes) {
    }
}
