package br.com.gestaorisco.api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.enums.NivelRisco;
import br.com.gestaorisco.api.model.enums.Zona;

public interface AreaRiscoRepository extends JpaRepository<AreaRisco, Integer> {

    // Filtra áreas por localidade, nível de risco, zona e simulação (parâmetros nulos são ignorados), ordenadas por nome.
    @Query("""
    select a from AreaRisco a join fetch a.localidade
    where (:localidadeId is null or a.localidade.id = :localidadeId )
    and (:nivelRisco is null or a.nivelRisco = :nivelRisco)
    and (:zona is null or a.zona = :zona)
    and (:simulacao is null or a.simulacao = :simulacao)
order by a.nome""")
    List<AreaRisco> filtrar(Integer localidadeId, NivelRisco nivelRisco, Zona zona, Boolean simulacao);

    default List<AreaRisco> filtrar(Integer localidadeId, NivelRisco nivelRisco, Zona zona) {
        return filtrar(localidadeId, nivelRisco, zona, null);
    }

    // Busca uma área pelo id já carregando localidade e endereços.
    @EntityGraph (attributePaths={"localidade", "enderecos"})
    @Query("select a from AreaRisco a where a.id = :id")
    Optional<AreaRisco> buscarDetalhe(Integer id);

    // Retorna o id da área mais próxima da coordenada informada, dentro do raio (km).
    // Distância por Haversine, igual ao ST_Distance_Sphere do MySQL, que o TiDB não tem.
    @Query(nativeQuery = true, value ="""
            select d.id_area_risco
            from (
                select a.id_area_risco,
                    6370986 * 2 * asin(least(1, sqrt(
                            power(sin(radians(:lat - a.latitude) / 2), 2)
                          + cos(radians(a.latitude)) * cos(radians(:lat))
                          * power(sin(radians(:lng - a.longitude) / 2), 2)))) as distanciaM
                from area_risco a
                where a.latitude is not null
                and a.longitude is not null
                and a.simulacao = :simulacao
            ) d
            where d.distanciaM <= :raioKm * 1000
            order by d.distanciaM
            limit 1
            """)
    // simulacao: procura só entre as áreas da simulação (ou só entre as reais).
    Optional<Integer> maisProxima(double lat, double lng, double raioKm, boolean simulacao);
}
