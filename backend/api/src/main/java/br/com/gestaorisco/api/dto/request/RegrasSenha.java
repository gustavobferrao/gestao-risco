package br.com.gestaorisco.api.dto.request;

import java.nio.charset.StandardCharsets;

import br.com.gestaorisco.api.exception.RegraNegocioException;

/**
 * Regras da senha, iguais no cadastro e na troca de senha esquecida.
 * BCrypt ignora tudo além de 72 bytes; o service confere os bytes (acentos contam 2).
 */
public final class RegrasSenha {

    public static final int MINIMO = 8;
    public static final int MAXIMO = 72;
    public static final String MENSAGEM = "Senha deve ter entre 8 e 72 caracteres";

    private RegrasSenha() {
    }

    /** O @Size conta caracteres; aqui confere os bytes que o BCrypt de fato usa. */
    public static void exigirValida(String senha) {
        if (senha == null || senha.length() < MINIMO || senha.getBytes(StandardCharsets.UTF_8).length > MAXIMO)
            throw new RegraNegocioException(MENSAGEM + " (letras com acento contam como 2).");
    }
}
