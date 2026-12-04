package br.com.gestaorisco.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import br.com.gestaorisco.api.model.enums.StatusPedido;

/**
 * areaRiscoId e areaRiscoNome são nulos quando o pedido não está ligado a uma área.
 * codigoIbge e cidade são nulos em pedidos antigos sem cidade.
 * usuarioTelefone: o agente precisa falar com quem pediu ajuda.
 * situacaoChegada: resposta do morador depois da conclusão (nula = ainda não respondeu);
 * abrigoChegada* e dataHoraSaidaAbrigo só com ABRIGO. pedidoOrigemId: pedido concluído
 * que este continua ("ainda preciso de ajuda").
 */
public record PedidoAjudaResponse(
        Integer id,
        String descricao,
        StatusPedido status,
        LocalDateTime dataHoraSolicitacao,
        BigDecimal latitude,
        BigDecimal longitude,
        Integer areaRiscoId,
        String areaRiscoNome,
        Integer usuarioId,
        String usuarioNome,
        String usuarioTelefone,
        String codigoIbge,
        String cidade,
        LocalDateTime dataHoraAtendimento,
        LocalDateTime dataHoraEncerramento,
        SituacaoChegada situacaoChegada,
        Integer abrigoChegadaId,
        String abrigoChegadaNome,
        LocalDateTime dataHoraChegada,
        LocalDateTime dataHoraSaidaAbrigo,
        Integer pedidoOrigemId) {

    /** Acessa usuario, areaRisco, localidade e abrigoChegada (LAZY): chamar dentro da transação do service. */
    public static PedidoAjudaResponse from(PedidoAjuda p) {
        AreaRisco area = p.getAreaRisco();
        Abrigo abrigo = p.getAbrigoChegada();
        Localidade cidade = p.getLocalidade();
        return new PedidoAjudaResponse(
                p.getId(),
                p.getDescricao(),
                p.getStatus(),
                p.getDataHoraSolicitacao(),
                p.getLatitude(),
                p.getLongitude(),
                area != null ? area.getId() : null,
                area != null ? area.getNome() : null,
                p.getUsuario().getId(),
                p.getUsuario().getNome(),
                p.getUsuario().getTelefone(),
                cidade != null ? cidade.getCodigoIbge() : null,
                cidade != null ? cidade.getNome() : null,
                p.getDataHoraAtendimento(),
                p.getDataHoraEncerramento(),
                p.getSituacaoChegada(),
                abrigo != null ? abrigo.getId() : null,
                abrigo != null ? abrigo.getNome() : null,
                p.getDataHoraChegada(),
                p.getDataHoraSaidaAbrigo(),
                p.getPedidoOrigem() != null ? p.getPedidoOrigem().getId() : null);
    }
}
