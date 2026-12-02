package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.NotBlank;

/** ID token que o front recebeu do Google Identity Services. */
public record GoogleLoginRequest(
        @NotBlank(message = "idToken é obrigatório")
        String idToken) {
}
