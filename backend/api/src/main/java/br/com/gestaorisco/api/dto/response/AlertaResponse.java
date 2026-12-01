package br.com.gestaorisco.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import br.com.gestaorisco.api.model.Alerta;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.enums.Severidade;
import br.com.gestaorisco.api.model.enums.StatusAlerta;

public record AlertaResponse(
        Integer id,
        String tipo,
        Severidade nivelSeveridade,
        StatusAlerta status,
        LocalDateTime dataEmissao,
        Integer orgaoId,
        String orgaoNome,
        List<AreaAfetada> areas,
        String instrucao) {

    /** Área do alerta, com a cidade e o ponto, para o app mostrar só os alertas da cidade e medir a distância até os abrigos. */
    public record AreaAfetada(
            Integer id,
            String nome,
            String codigoIbge,
            String cidade,
            BigDecimal latitude,
            BigDecimal longitude) {

        static AreaAfetada from(AreaRisco a) {
            Localidade l = a.getLocalidade();
            return new AreaAfetada(a.getId(), a.getNome(),
                    l == null ? null : l.getCodigoIbge(),
                    l == null ? null : l.getNome(),
                    a.getLatitude(), a.getLongitude());
        }
    }

    /** Acessa orgao, areasRisco e a localidade de cada área (LAZY): chamar dentro da transação do service. */
    public static AlertaResponse from(Alerta a) {
        return new AlertaResponse(
                a.getId(),
                a.getTipo(),
                a.getNivelSeveridade(),
                a.getStatus(),
                a.getDataEmissao(),
                a.getOrgao().getId(),
                a.getOrgao().getNome(),
                a.getAreasRisco().stream()
                        .map(AreaAfetada::from)
                        .sorted(Comparator.comparing(AreaAfetada::nome))
                        .toList(),
                a.getInstrucao());
    }
}
