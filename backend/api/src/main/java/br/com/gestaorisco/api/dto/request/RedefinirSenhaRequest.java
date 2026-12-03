package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Terceiro passo: a senha nova, com o comprovante de que as respostas estavam certas. */
public record RedefinirSenhaRequest(

        @NotBlank(message = "Responda as perguntas novamente")
        String tokenRedefinicao,

        @NotBlank(message = "Senha é obrigatória")
        @Size(min = RegrasSenha.MINIMO, max = RegrasSenha.MAXIMO, message = RegrasSenha.MENSAGEM)
        String novaSenha) {
}
