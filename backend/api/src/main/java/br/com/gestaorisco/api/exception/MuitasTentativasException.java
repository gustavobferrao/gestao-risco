package br.com.gestaorisco.api.exception;

/** Limite de tentativas ou de requisições atingido: vira 429 com mensagem genérica. */
public class MuitasTentativasException extends RuntimeException {

    public static final String MENSAGEM = "Muitas tentativas. Aguarde alguns minutos e tente novamente.";

    private final long segundosParaLiberar;

    public MuitasTentativasException(long segundosParaLiberar) {
        super(MENSAGEM);
        this.segundosParaLiberar = segundosParaLiberar;
    }

    public long getSegundosParaLiberar() {
        return segundosParaLiberar;
    }
}
