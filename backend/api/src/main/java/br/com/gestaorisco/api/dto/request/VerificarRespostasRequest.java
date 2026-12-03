package br.com.gestaorisco.api.dto.request;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Segundo passo: as 3 respostas, na ordem das perguntas. */
public record VerificarRespostasRequest(

        @NotBlank(message = "E-mail é obrigatório")
        @Email(message = "E-mail inválido")
        @Size(max = 254, message = "E-mail deve ter no máximo 254 caracteres")
        String email,

        @NotNull(message = "Responda as 3 perguntas")
        @Size(min = 3, max = 3, message = "Responda as 3 perguntas")
        List<@NotBlank(message = "Responda as 3 perguntas")
             @Size(max = 60, message = "A resposta deve ter no máximo 60 caracteres") String> respostas) {
}
