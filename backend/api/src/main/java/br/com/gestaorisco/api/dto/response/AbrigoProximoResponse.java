package br.com.gestaorisco.api.dto.response;

import java.math.BigDecimal;

import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.TipoAbrigo;
import br.com.gestaorisco.api.view.AbrigoProximoView;

/**
 * Abrigo com a distância (km) até o ponto de referência: a coordenada consultada
 * em /proximos ou o centro da cidade em /api/abrigos?ibge=.
 * Candidatos ainda não têm capacidade, vagas nem telefone (nulos).
 */
public record AbrigoProximoResponse(
        Integer id,
        String nome,
        String telefone,
        String logradouro,
        String bairro,
        String cep,
        Integer capacidadeTotal,
        Integer vagasDisponiveis,
        BigDecimal latitude,
        BigDecimal longitude,
        double distanciaKm,
        SituacaoAbrigo situacao,
        TipoAbrigo tipo,
        String fonte) {

    public static AbrigoProximoResponse from(Abrigo a, double distanciaKm) {
        return new AbrigoProximoResponse(
                a.getId(),
                a.getNome(),
                a.getTelefone(),
                a.getLogradouro(),
                a.getBairro(),
                a.getCep(),
                a.getCapacidadeTotal(),
                a.getVagasDisponiveis(),
                a.getLatitude(),
                a.getLongitude(),
                distanciaKm,
                a.getSituacao(),
                a.getTipo(),
                a.getFonte());
    }

    public static AbrigoProximoResponse from(AbrigoProximoView v) {
        return new AbrigoProximoResponse(
                v.getId(),
                v.getNome(),
                v.getTelefone(),
                v.getLogradouro(),
                v.getBairro(),
                v.getCep(),
                v.getCapacidadeTotal(),
                v.getVagasDisponiveis(),
                v.getLatitude(),
                v.getLongitude(),
                v.getDistanciaKm() == null ? 0 : v.getDistanciaKm(),
                v.getSituacao() == null ? null : SituacaoAbrigo.valueOf(v.getSituacao()),
                v.getTipo() == null ? null : TipoAbrigo.valueOf(v.getTipo()),
                v.getFonte());
    }

    /** Cópia com outras vagas (na simulação, as vagas reais menos quem está no abrigo pelo exercício). */
    public AbrigoProximoResponse comVagas(Integer vagas) {
        return new AbrigoProximoResponse(id, nome, telefone, logradouro, bairro, cep, capacidadeTotal, vagas,
                latitude, longitude, distanciaKm, situacao, tipo, fonte);
    }
}
