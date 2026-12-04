package br.com.gestaorisco.api.model.enums;

/**
 * Resposta do morador, depois que o agente conclui o pedido, sobre onde ele está (script 16).
 * ABRIGO ocupa uma vaga do abrigo escolhido; PRECISA_AJUDA abre um novo pedido.
 */
public enum SituacaoChegada {
    ABRIGO, LOCAL_SEGURO, PRECISA_AJUDA
}
