package br.com.gestaorisco.api.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Previsão de 5 dias do INMET para um município.
 * {@code desatualizada} = o INMET não respondeu e estes são os últimos dados bons, de {@code atualizadoEm}.
 */
public record PrevisaoResponse(
    String codigoIbge,
    String cidade,
    String uf,
    List<Dia> dias,
    Instant atualizadoEm,
    boolean desatualizada,
    String fonte
) {

    /**
     * {@code condicao} resume o céu do dia para o ícone: tempestade, chuva-forte, chuva, nublado ou sol.
     * {@code periodos} só vem nos dias em que o INMET separa manhã, tarde e noite (os 2 primeiros).
     */
    public record Dia(
        LocalDate data,
        String diaSemana,
        String resumo,
        String condicao,
        Integer tempMin,
        Integer tempMax,
        Integer umidadeMin,
        Integer umidadeMax,
        String ventoDirecao,
        String ventoIntensidade,
        List<Periodo> periodos
    ) {
    }

    public record Periodo(
        String periodo,
        String resumo,
        String condicao,
        Integer tempMin,
        Integer tempMax
    ) {
    }
}
