package br.com.gestaorisco.api.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.AvisoSeguro;

public interface AvisoSeguroRepository extends JpaRepository<AvisoSeguro, Integer> {

    // Último aviso do morador (da simulação ou real) a partir de um horário (o aviso vale por um tempo).
    Optional<AvisoSeguro> findFirstByUsuarioIdAndSimulacaoAndDataHoraAfterOrderByDataHoraDesc(
            Integer usuarioId, boolean simulacao, LocalDateTime desde);

    // Avisos da cidade a partir de um horário (só os da simulação ou só os reais), mais recentes primeiro.
    @Query("""
        select a from AvisoSeguro a
        join a.localidade l
        where l.codigoIbge = :ibge and a.dataHora > :desde and a.simulacao = :simulacao
        order by a.dataHora desc
        """)
    List<AvisoSeguro> daCidade(@Param("ibge") String ibge, @Param("desde") LocalDateTime desde,
                               @Param("simulacao") boolean simulacao);
}
