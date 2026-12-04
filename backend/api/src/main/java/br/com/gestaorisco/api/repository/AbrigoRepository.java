package br.com.gestaorisco.api.repository;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.view.AbrigoProximoView;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/*
 * Distâncias em metros pela fórmula de Haversine, com o raio da Terra do
 * ST_Distance_Sphere do MySQL (6.370.986 m): o resultado é o mesmo, mas roda
 * também no TiDB, que não tem funções geográficas.
 */
public interface AbrigoRepository extends JpaRepository<Abrigo, Integer> {

    // só abrigos confirmados (ATIVO) e com vaga
    @Query(nativeQuery = true, value = """
        select a.id_abrigo as id, a.nome, a.telefone,
            a.logradouro, a.bairro, a.cep,
            a.capacidade_total as capacidadeTotal,
            a.vagas_disponiveis as vagasDisponiveis,
            a.latitude, a.longitude, a.situacao, a.tipo, a.fonte,
            round(6370986 * 2 * asin(least(1, sqrt(
                    power(sin(radians(:lat - a.latitude) / 2), 2)
                  + cos(radians(a.latitude)) * cos(radians(:lat))
                  * power(sin(radians(:lng - a.longitude) / 2), 2)))) / 1000, 1) as distanciaKm
        from abrigo a
        where a.latitude is not null and a.longitude is not null
            and a.situacao = 'ATIVO'
            and a.vagas_disponiveis > 0
        order by distanciaKm
        limit :limite""")
    List<AbrigoProximoView> proximos(double lat, double lng, int limite);

    /**
     * Abrigos da cidade com a distância medida do centro (sede) dela.
     * Respeita o raio da cidade (localidade.raio_abrigos_km), quando houver.
     * situacao nula = todas.
     */
    @Query(nativeQuery = true, value = """
        select d.id, d.nome, d.telefone, d.logradouro, d.bairro, d.cep,
            d.capacidadeTotal, d.vagasDisponiveis,
            d.latitude, d.longitude, d.situacao, d.tipo, d.fonte,
            round(d.distanciaM / 1000, 1) as distanciaKm
        from (
            select a.id_abrigo as id, a.nome, a.telefone,
                a.logradouro, a.bairro, a.cep,
                a.capacidade_total as capacidadeTotal,
                a.vagas_disponiveis as vagasDisponiveis,
                a.latitude, a.longitude, a.situacao, a.tipo, a.fonte,
                l.raio_abrigos_km as raioKm,
                6370986 * 2 * asin(least(1, sqrt(
                        power(sin(radians(l.latitude - a.latitude) / 2), 2)
                      + cos(radians(a.latitude)) * cos(radians(l.latitude))
                      * power(sin(radians(l.longitude - a.longitude) / 2), 2)))) as distanciaM
            from abrigo a
            join localidade l on l.id_localidade = a.fk_id_localidade
            where l.id_localidade = :localidadeId
                and a.latitude is not null and a.longitude is not null
                and (:situacao is null or a.situacao = :situacao)
        ) d
        where d.raioKm is null or d.distanciaM <= d.raioKm * 1000
        order by distanciaKm, d.nome
        limit :limite""")
    List<AbrigoProximoView> daCidade(int localidadeId, String situacao, int limite);

    /**
     * Ocupa uma vaga de um abrigo ATIVO em uma só instrução, para duas confirmações
     * ao mesmo tempo não passarem da capacidade. Devolve 0 se o abrigo está lotado.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
        update abrigo set vagas_disponiveis = vagas_disponiveis - 1
         where id_abrigo = :id and situacao = 'ATIVO' and vagas_disponiveis > 0""")
    int ocuparVaga(int id);

    /** Devolve uma vaga, sem passar da capacidade total. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
        update abrigo set vagas_disponiveis = vagas_disponiveis + 1
         where id_abrigo = :id and vagas_disponiveis < capacidade_total""")
    int liberarVaga(int id);
}
