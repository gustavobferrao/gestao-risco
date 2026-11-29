package br.com.gestaorisco.api.service;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import br.com.gestaorisco.api.dto.response.AvisosMeteorologicosResponse;
import br.com.gestaorisco.api.dto.response.AvisosMeteorologicosResponse.Aviso;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse.Dia;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse.Periodo;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException;
import br.com.gestaorisco.api.integracao.InmetClient;
import br.com.gestaorisco.api.integracao.InmetClient.AvisoInmet;
import br.com.gestaorisco.api.integracao.InmetClient.AvisosAtivos;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.repository.LocalidadeRepository;

/**
 * Previsão e avisos do INMET por município, com cache em memória.
 * O navegador nunca chama o INMET: aqui há cache, timeout e a última resposta boa
 * para quando o INMET cair (a tela mostra "atualizado às ...").
 */
@Service
public class PrevisaoService {

    static final Duration VALIDADE_PREVISAO = Duration.ofHours(1);
    static final Duration VALIDADE_AVISOS = Duration.ofMinutes(10);
    // INMET fora: espera isto antes de tentar de novo, para não pagar o timeout a cada tela
    static final Duration ESPERA_APOS_FALHA = Duration.ofMinutes(1);
    static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private static final String FONTE = "INMET";
    private static final List<String> PERIODOS = List.of("manha", "tarde", "noite");
    private static final DateTimeFormatter DATA_INMET = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA_INMET = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    // da mais grave para a mais leve: o dia mostra a pior condição entre manhã, tarde e noite
    private static final List<String> CONDICOES = List.of("tempestade", "chuva-forte", "chuva", "nublado", "sol");

    private final InmetClient inmet;
    private final LocalidadeRepository localidadeRepository;
    private final Clock relogio;

    private final Map<String, Guardado<PrevisaoResponse>> previsoes = new ConcurrentHashMap<>();
    private volatile Guardado<AvisosAtivos> avisos;

    @Autowired
    public PrevisaoService(InmetClient inmet, LocalidadeRepository localidadeRepository) {
        this(inmet, localidadeRepository, Clock.system(BRASILIA));
    }

    PrevisaoService(InmetClient inmet, LocalidadeRepository localidadeRepository, Clock relogio) {
        this.inmet = inmet;
        this.localidadeRepository = localidadeRepository;
        this.relogio = relogio;
    }

    // ------------------------------------------------------------------ previsão

    public PrevisaoResponse previsao(String codigoIbge) {
        Localidade cidade = cidade(codigoIbge);
        Guardado<PrevisaoResponse> g = buscarComReserva(previsoes.get(codigoIbge), VALIDADE_PREVISAO,
            () -> montarPrevisao(cidade, inmet.previsao(codigoIbge)));
        previsoes.put(codigoIbge, g);
        PrevisaoResponse p = g.valor();
        return new PrevisaoResponse(p.codigoIbge(), p.cidade(), p.uf(), p.dias(), g.buscadoEm(), g.reserva(), FONTE);
    }

    private PrevisaoResponse montarPrevisao(Localidade cidade, Map<String, Map<String, Object>> porData) {
        List<Dia> dias = new ArrayList<>();
        porData.forEach((dataTexto, campos) -> {
            LocalDate data = data(dataTexto);
            Dia dia = data == null || campos == null ? null : dia(data, campos);
            if (dia != null) dias.add(dia);
        });
        dias.sort(Comparator.comparing(Dia::data));
        return new PrevisaoResponse(cidade.getCodigoIbge(), cidade.getNome(), cidade.getUf(), dias, null, false, FONTE);
    }

    @SuppressWarnings("unchecked")
    private static Dia dia(LocalDate data, Map<String, Object> campos) {
        List<Map<String, Object>> partes = new ArrayList<>();
        List<Periodo> periodos = new ArrayList<>();
        for (String nome : PERIODOS) {
            if (campos.get(nome) instanceof Map<?, ?> p && p.get("resumo") != null) {
                Map<String, Object> periodo = (Map<String, Object>) p;
                partes.add(periodo);
                periodos.add(new Periodo(nome, texto(periodo.get("resumo")), condicao(texto(periodo.get("resumo"))),
                    inteiro(periodo.get("temp_min")), inteiro(periodo.get("temp_max"))));
            }
        }
        if (partes.isEmpty()) {
            if (campos.get("resumo") == null) return null; // município sem previsão: dia vazio
            partes.add(campos);
        }

        // o dia herda o texto e o vento do período mais grave
        Map<String, Object> pior = partes.stream()
            .min(Comparator.comparingInt(p -> CONDICOES.indexOf(condicao(texto(p.get("resumo"))))))
            .orElseThrow();
        String resumo = texto(pior.get("resumo"));
        return new Dia(
            data,
            texto(partes.get(0).get("dia_semana")),
            resumo,
            condicao(resumo),
            minimo(partes, "temp_min"),
            maximo(partes, "temp_max"),
            minimo(partes, "umidade_min"),
            maximo(partes, "umidade_max"),
            texto(pior.get("dir_vento")),
            texto(pior.get("int_vento")),
            periodos.isEmpty() ? List.of() : periodos);
    }

    /** Resumo do INMET ("Muitas nuvens com pancadas de chuva e trovoadas") -> ícone do app. */
    static String condicao(String resumo) {
        String r = semAcento(resumo == null ? "" : resumo.toLowerCase());
        if (r.contains("trovoada") || r.contains("tempestade")) return "tempestade";
        if (r.contains("chuva forte") || r.contains("chuvas fortes") || r.contains("chuva intensa")) return "chuva-forte";
        if (r.contains("chuv") || r.contains("pancada") || r.contains("garoa") || r.contains("chuvisco")) return "chuva";
        // "sol" como palavra: "isolada" não conta
        if (r.contains("poucas nuvens") || r.contains("ceu claro") || r.matches(".*\\bsol\\b.*")) return "sol";
        return "nublado";
    }

    // ------------------------------------------------------------------ avisos

    public AvisosMeteorologicosResponse avisos(String codigoIbge) {
        cidade(codigoIbge);
        // uma chamada traz os avisos do Brasil inteiro: o cache é um só para todas as cidades
        Guardado<AvisosAtivos> g = buscarComReserva(avisos, VALIDADE_AVISOS, inmet::avisosAtivos);
        avisos = g;

        LocalDateTime agora = LocalDateTime.now(relogio.withZone(BRASILIA));
        Map<Long, AvisoInmet> unicos = new LinkedHashMap<>();
        // um aviso que começou hoje e termina amanhã aparece em "hoje" e em "futuro"
        for (List<AvisoInmet> lista : Arrays.asList(g.valor().hoje(), g.valor().futuro()))
            if (lista != null) lista.forEach(a -> unicos.putIfAbsent(a.id(), a));

        List<Aviso> doMunicipio = unicos.values().stream()
            .filter(a -> !Boolean.TRUE.equals(a.encerrado()))
            .filter(a -> cobre(a, codigoIbge))
            .map(a -> aviso(a, agora))
            .filter(Objects::nonNull)
            .filter(a -> !a.fim().isBefore(agora))
            .sorted(Comparator.comparing(Aviso::inicio).thenComparing(Aviso::id))
            .toList();

        return new AvisosMeteorologicosResponse(codigoIbge, doMunicipio, g.buscadoEm(), g.reserva(), FONTE);
    }

    private static boolean cobre(AvisoInmet a, String codigoIbge) {
        if (a.geocodes() == null) return false;
        return Arrays.stream(a.geocodes().split(",")).map(String::trim).anyMatch(codigoIbge::equals);
    }

    private static Aviso aviso(AvisoInmet a, LocalDateTime agora) {
        LocalDateTime inicio = dataHora(a.inicio());
        LocalDateTime fim = dataHora(a.fim());
        if (inicio == null || fim == null) return null;
        return new Aviso(a.id(), a.descricao(), a.severidade(), nivel(a.severidade()), inicio, fim,
            !inicio.isAfter(agora), a.aviso_cor(),
            a.riscos() == null ? List.of() : a.riscos().stream().map(String::trim).toList(),
            a.instrucoes() == null ? List.of() : a.instrucoes().stream().map(String::trim).filter(s -> !s.isEmpty()).toList(),
            a.poligono());
    }

    /** Escala do INMET -> escala do app. */
    static String nivel(String severidadeInmet) {
        String s = semAcento(severidadeInmet == null ? "" : severidadeInmet.toLowerCase());
        if (s.contains("grande perigo")) return "critico";
        if (s.contains("potencial")) return "medio";
        if (s.contains("perigo")) return "alto";
        return "info";
    }

    // ------------------------------------------------------------------ cache

    /** {@code reserva} = o INMET falhou em {@code falhouEm} e este é o último valor bom. */
    private record Guardado<T>(T valor, Instant buscadoEm, boolean reserva, Instant falhouEm) {
    }

    /**
     * Devolve o guardado se ainda vale; senão busca de novo. Se o INMET falhar e houver
     * uma resposta anterior, devolve ela marcada como reserva; sem nenhuma, repassa o 503.
     */
    private <T> Guardado<T> buscarComReserva(Guardado<T> atual, Duration validade, Supplier<T> buscar) {
        Instant agora = relogio.instant();
        if (atual != null) {
            boolean vale = atual.buscadoEm().plus(validade).isAfter(agora);
            boolean esperando = atual.reserva() && atual.falhouEm().plus(ESPERA_APOS_FALHA).isAfter(agora);
            if (vale || esperando) return atual;
        }
        try {
            return new Guardado<>(buscar.get(), agora, false, null);
        } catch (ServicoExternoIndisponivelException e) {
            if (atual == null) throw e;
            return new Guardado<>(atual.valor(), atual.buscadoEm(), true, agora);
        }
    }

    // ------------------------------------------------------------------ apoio

    private Localidade cidade(String codigoIbge) {
        return localidadeRepository.findByCodigoIbge(codigoIbge)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Cidade com código IBGE " + codigoIbge + " não encontrada."));
    }

    private static LocalDate data(String texto) {
        try {
            return LocalDate.parse(texto, DATA_INMET);
        } catch (DateTimeParseException | NullPointerException e) {
            return null;
        }
    }

    private static LocalDateTime dataHora(String texto) {
        try {
            return LocalDateTime.parse(texto.trim(), DATA_HORA_INMET);
        } catch (DateTimeParseException | NullPointerException e) {
            return null;
        }
    }

    private static String texto(Object o) {
        if (o == null) return null;
        String s = o.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Integer inteiro(Object o) {
        if (o instanceof Number n) return n.intValue();
        try {
            return o == null ? null : (int) Math.round(Double.parseDouble(o.toString().trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer minimo(List<Map<String, Object>> partes, String campo) {
        return partes.stream().map(p -> inteiro(p.get(campo))).filter(Objects::nonNull).min(Integer::compare).orElse(null);
    }

    private static Integer maximo(List<Map<String, Object>> partes, String campo) {
        return partes.stream().map(p -> inteiro(p.get(campo))).filter(Objects::nonNull).max(Integer::compare).orElse(null);
    }

    private static String semAcento(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
