package br.com.gestaorisco.api.dto.request;

import java.util.List;

import org.hibernate.validator.constraints.br.CPF;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cadastro público de usuário. O perfil é sempre CIDADAO (definido no service). */
public record CadastroRequest(

        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
        String nome,

        @NotBlank(message = "CPF é obrigatório")
        @Pattern(regexp = "\\d{11}", message = "CPF deve conter somente os 11 dígitos")
        @CPF(message = "CPF inválido")
        String cpf,

        @NotBlank(message = "Telefone é obrigatório")
        @Pattern(regexp = "\\d{10,11}", message = "Telefone deve conter somente dígitos, com DDD")
        String telefone,

        @NotBlank(message = "E-mail é obrigatório")
        @Email(message = "E-mail inválido")
        @Size(max = 254, message = "E-mail deve ter no máximo 254 caracteres")
        String email,

        @NotBlank(message = "Senha é obrigatória")
        @Size(min = RegrasSenha.MINIMO, max = RegrasSenha.MAXIMO, message = RegrasSenha.MENSAGEM)
        String senha,

        /* Opcional (fortemente incentivado na tela). Inválido = a conta não é criada. */
        @Valid
        EnderecoRequest endereco,

        /*
         * 3 perguntas de segurança para recuperar a senha. Obrigatórias no cadastro
         * público (conferido no service); ignoradas quando um agente cadastra outro,
         * porque só o dono da conta pode conhecer as respostas.
         */
        @Size(min = 3, max = 3, message = "Cadastre exatamente 3 perguntas de segurança")
        List<@Valid PerguntaSegurancaRequest> perguntasSeguranca) {

    /** Cadastro sem endereço e sem perguntas (agentes e testes). */
    public CadastroRequest(String nome, String cpf, String telefone, String email, String senha) {
        this(nome, cpf, telefone, email, senha, null, null);
    }

    /** Cadastro sem perguntas de segurança (agentes e testes). */
    public CadastroRequest(String nome, String cpf, String telefone, String email, String senha,
                           EnderecoRequest endereco) {
        this(nome, cpf, telefone, email, senha, endereco, null);
    }
}
