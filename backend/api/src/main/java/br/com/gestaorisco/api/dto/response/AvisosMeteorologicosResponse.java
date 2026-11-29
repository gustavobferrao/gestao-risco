package br.com.gestaorisco.api.dto.response;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** Avisos do INMET que cobrem o município, em vigor ou já emitidos para os próximos dias. */
public record AvisosMeteorologicosResponse(
    String codigoIbge,
    List<Aviso> avisos,
    Instant atualizadoEm,
    boolean desatualizada,
    String fonte
) {

    /**
     * {@code nivel} é a escala do app: Perigo Potencial = medio, Perigo = alto, Grande Perigo = critico.
     * {@code inicio}/{@code fim} no horário de Brasília. {@code poligonoGeoJson} é a área do aviso, em texto.
     */
    public record Aviso(
        Long id,
        String descricao,
        String severidade,
        String nivel,
        LocalDateTime inicio,
        LocalDateTime fim,
        boolean emVigor,
        String cor,
        List<String> riscos,
        List<String> instrucoes,
        String poligonoGeoJson
    ) {
    }
}
