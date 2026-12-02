package br.com.gestaorisco.api.dto.response;

import java.math.BigDecimal;

/**
 * Simulação do simpósio. ativa = o app mostra o botão "Entrar na simulação".
 * local, latitude e longitude: onde o participante "está" (a faculdade);
 * codigoIbge, cidade e uf: a cidade desse ponto. Desligada, só "ativa" vem preenchido.
 */
public record SimulacaoResponse(
        boolean ativa,
        String local,
        BigDecimal latitude,
        BigDecimal longitude,
        String codigoIbge,
        String cidade,
        String uf) {

    public static SimulacaoResponse desligada() {
        return new SimulacaoResponse(false, null, null, null, null, null, null);
    }
}
