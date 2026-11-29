package br.com.gestaorisco.api.repository;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.view.AbrigoProximoView;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AbrigoRepository extends JpaRepository<Abrigo, Integer> {

    // só abrigos confirmados (ATIVO) e com vaga
    @Query(nativeQuery = true, value = """
        select a.id_abrigo as id, a.nome, a.telefone,
            a.logradouro, a.bairro, a.cep,
            a.capacidade_total as capacidadeTotal,
            a.vagas_disponiveis as vagasDisponiveis,
            a.latitude, a.longitude, a.situacao, a.tipo, a.fonte,
            round(ST_Distance_Sphere(point(a.longitude, a.latitude),
                                        point(:lng, :lat)) / 1000, 1) as distanciaKm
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
        select a.id_abrigo as id, a.nome, a.telefone,
            a.logradouro, a.bairro, a.cep,
            a.capacidade_total as capacidadeTotal,
            a.vagas_disponiveis as vagasDisponiveis,
            a.latitude, a.longitude, a.situacao, a.tipo, a.fonte,
            round(ST_Distance_Sphere(point(a.longitude, a.latitude),
                                        point(l.longitude, l.latitude)) / 1000, 1) as distanciaKm
        from abrigo a
        join localidade l on l.id_localidade = a.fk_id_localidade
        where l.id_localidade = :localidadeId
            and a.latitude is not null and a.longitude is not null
            and (:situacao is null or a.situacao = :situacao)
            and (l.raio_abrigos_km is null
                 or ST_Distance_Sphere(point(a.longitude, a.latitude),
                                       point(l.longitude, l.latitude)) <= l.raio_abrigos_km * 1000)
        order by distanciaKm, a.nome
        limit :limite""")
    List<AbrigoProximoView> daCidade(int localidadeId, String situacao, int limite);
}
