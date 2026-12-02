package br.com.gestaorisco.api.dto.response;

/**
 * Resposta de login e cadastro: o token do SafeZone (vai em
 * Authorization: Bearer nas próximas chamadas) e os dados do usuário.
 */
public record SessaoResponse(String token, UsuarioResponse usuario) {
}
