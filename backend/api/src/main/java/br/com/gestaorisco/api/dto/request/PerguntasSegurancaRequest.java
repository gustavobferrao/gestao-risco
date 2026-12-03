package br.com.gestaorisco.api.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Usuário logado cadastra ou troca as 3 perguntas. Pede a senha atual para confirmar que é o dono. */
public record PerguntasSegurancaRequest(

        @NotBlank(message = "Informe sua senha atual")
        String senhaAtual,

        @NotNull(message = "Cadastre exatamente 3 perguntas de segurança")
        @Size(min = 3, max = 3, message = "Cadastre exatamente 3 perguntas de segurança")
        List<@Valid PerguntaSegurancaRequest> perguntas) {
}
