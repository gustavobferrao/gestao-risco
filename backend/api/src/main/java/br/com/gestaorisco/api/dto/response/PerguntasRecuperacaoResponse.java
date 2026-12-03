package br.com.gestaorisco.api.dto.response;

import java.util.List;

/** As 3 perguntas a responder. Nunca diz se o e-mail existe. */
public record PerguntasRecuperacaoResponse(List<String> perguntas) {
}
