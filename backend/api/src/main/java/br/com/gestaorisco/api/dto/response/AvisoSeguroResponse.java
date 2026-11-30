package br.com.gestaorisco.api.dto.response;

import java.time.LocalDateTime;

import br.com.gestaorisco.api.model.Alerta;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.AvisoSeguro;
import br.com.gestaorisco.api.model.Localidade;

/** Aviso de "estou seguro". Área, cidade e alerta são nulos quando não informados. */
public record AvisoSeguroResponse(
        Integer id,
        String mensagem,
        LocalDateTime dataHora,
        Integer usuarioId,
        String usuarioNome,
        String usuarioTelefone,
        Integer areaRiscoId,
        String areaRiscoNome,
        String codigoIbge,
        String cidade,
        Integer alertaId,
        String alertaTipo) {

    /** Acessa usuario, área, cidade e alerta (LAZY): chamar dentro da transação do service. */
    public static AvisoSeguroResponse from(AvisoSeguro a) {
        AreaRisco area = a.getAreaRisco();
        Localidade cidade = a.getLocalidade();
        Alerta alerta = a.getAlerta();
        return new AvisoSeguroResponse(
                a.getId(),
                a.getMensagem(),
                a.getDataHora(),
                a.getUsuario().getId(),
                a.getUsuario().getNome(),
                a.getUsuario().getTelefone(),
                area != null ? area.getId() : null,
                area != null ? area.getNome() : null,
                cidade != null ? cidade.getCodigoIbge() : null,
                cidade != null ? cidade.getNome() : null,
                alerta != null ? alerta.getId() : null,
                alerta != null ? alerta.getTipo() : null);
    }
}
