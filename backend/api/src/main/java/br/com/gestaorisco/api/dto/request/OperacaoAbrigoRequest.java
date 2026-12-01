package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Dados que o agente informa para o abrigo funcionar: ao confirmar um candidato
 * e ao atualizar as vagas de um abrigo ativo.
 */
public record OperacaoAbrigoRequest(

        @NotNull(message = "Informe a capacidade total")
        @Min(value = 1, message = "A capacidade deve ser maior que zero")
        @Max(value = 100000, message = "Capacidade acima do permitido")
        Integer capacidadeTotal,

        @NotNull(message = "Informe as vagas disponíveis")
        @Min(value = 0, message = "As vagas não podem ser negativas")
        Integer vagasDisponiveis,

        @NotNull(message = "Informe o telefone do abrigo")
        @Pattern(regexp = "\\d{10,15}", message = "Telefone deve ter de 10 a 15 dígitos, com DDD")
        String telefone) {
}
