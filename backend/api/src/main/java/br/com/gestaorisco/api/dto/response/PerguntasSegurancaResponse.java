package br.com.gestaorisco.api.dto.response;

import java.util.List;

/**
 * Situação das perguntas do usuário logado (só as perguntas, nunca as respostas).
 * disponivel = false: a conta só entra pelo Google e não usa este recurso.
 */
public record PerguntasSegurancaResponse(boolean disponivel, boolean configuradas, List<String> perguntas) {
}
