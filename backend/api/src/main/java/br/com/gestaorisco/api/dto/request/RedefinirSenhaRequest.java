package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(

        /* token do link (43 caracteres base64url); o tamanho só barra lixo */
        @NotBlank(message = "Link inválido")
        @Size(max = 100, message = "Link inválido")
        String token,

        /* mesma regra do cadastro: BCrypt ignora tudo além de 72 bytes */
        @NotBlank(message = "Senha é obrigatória")
        @Size(min = 8, max = 72, message = "Senha deve ter entre 8 e 72 caracteres")
        String novaSenha) {
}
