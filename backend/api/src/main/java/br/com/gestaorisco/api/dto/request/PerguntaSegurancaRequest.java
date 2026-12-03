package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Uma pergunta de segurança escrita pelo próprio usuário, com a resposta dele. */
public record PerguntaSegurancaRequest(

        @NotBlank(message = "Escreva a pergunta")
        @Size(min = 8, max = 150, message = "A pergunta deve ter entre 8 e 150 caracteres")
        String pergunta,

        /* Normalizada antes do hash; BCrypt ignora além de 72 bytes. */
        @NotBlank(message = "Escreva a resposta")
        @Size(min = 3, max = 60, message = "A resposta deve ter entre 3 e 60 caracteres")
        String resposta) {
}
