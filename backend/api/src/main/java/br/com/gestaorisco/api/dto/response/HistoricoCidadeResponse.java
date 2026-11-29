package br.com.gestaorisco.api.dto.response;

import java.time.LocalDate;
import java.util.List;

/**
 * Histórico de desastres da cidade (Atlas Digital de Desastres no Brasil).
 * porAno e porTipo somam os registros; maiores = os de mais pessoas atingidas.
 * anoInicio/anoFim: período coberto pela fonte, não só os anos com registro.
 */
public record HistoricoCidadeResponse(
        String codigoIbge,
        String cidade,
        String uf,
        int anoInicio,
        int anoFim,
        String fonte,
        Totais totais,
        List<PorAno> porAno,
        List<PorTipo> porTipo,
        List<Evento> maiores) {

    public record Totais(int eventos, int mortos, int desabrigados, int desalojados) {}

    public record PorAno(int ano, int eventos, int mortos, int desabrigados, int desalojados) {}

    public record PorTipo(String tipo, int eventos, int mortos, int desabrigados, int desalojados) {}

    public record Evento(LocalDate data, String tipo, int mortos, int desabrigados, int desalojados) {}
}
