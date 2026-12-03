package br.com.gestaorisco.api.dto.response;

/** Respostas certas: comprovante de uso único para trocar a senha, válido por alguns minutos. */
public record RespostasConferidasResponse(String tokenRedefinicao, long validadeMinutos) {
}
