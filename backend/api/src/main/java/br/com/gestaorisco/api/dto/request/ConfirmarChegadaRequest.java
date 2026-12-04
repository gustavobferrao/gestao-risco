package br.com.gestaorisco.api.dto.request;

import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Resposta do morador à pergunta "você chegou a um local seguro?".
 * abrigoId é obrigatório só para ABRIGO; mensagem é opcional e vai no novo
 * pedido quando a situação é PRECISA_AJUDA.
 */
public record ConfirmarChegadaRequest(

        @NotNull(message = "Informe onde você está")
        SituacaoChegada situacao,

        Integer abrigoId,

        @Size(max = 500, message = "A mensagem pode ter até 500 caracteres")
        String mensagem) {
}
