package br.com.gestaorisco.api.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import br.com.gestaorisco.api.model.enums.StatusPedido;
import java.time.LocalDateTime;

public interface PedidoAjudaRepository extends JpaRepository<PedidoAjuda, Integer> {

    // Lista os pedidos de um usuário (os da simulação ou os reais), mais recentes primeiro.
    List<PedidoAjuda> findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(Integer usuarioId, boolean simulacao);

    // Fila do agente: pedidos com um dos status, da cidade e da área (filtros opcionais),
    // só os da simulação ou só os reais, mais antigos primeiro.
    @Query("""
        select p from PedidoAjuda p
        left join p.localidade l
        left join p.areaRisco a
        where p.status in :status
          and (:ibge is null or l.codigoIbge = :ibge)
          and (:areaId is null or a.id = :areaId)
          and p.simulacao = :simulacao
        order by p.dataHoraSolicitacao asc
        """)
    List<PedidoAjuda> fila(@Param("status") Collection<StatusPedido> status,
                           @Param("ibge") String ibge,
                           @Param("areaId") Integer areaId,
                           @Param("simulacao") boolean simulacao);

    /**
     * Grava a resposta de chegada só se o pedido ainda não tem uma.
     * Devolve 0 quando outra resposta chegou antes (garante uma confirmação por pedido).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        update PedidoAjuda p
           set p.situacaoChegada = :situacao, p.dataHoraChegada = :agora
         where p.id = :id and p.situacaoChegada is null
        """)
    int marcarChegada(@Param("id") Integer id,
                      @Param("situacao") SituacaoChegada situacao,
                      @Param("agora") LocalDateTime agora);

    /**
     * Registra a saída do abrigo só se o morador ainda está nele.
     * Devolve 0 quando a saída já foi registrada.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        update PedidoAjuda p
           set p.dataHoraSaidaAbrigo = :agora
         where p.id = :id and p.abrigoChegada is not null and p.dataHoraSaidaAbrigo is null
        """)
    int marcarSaidaAbrigo(@Param("id") Integer id, @Param("agora") LocalDateTime agora);

    // Pessoas da simulação ainda dentro do abrigo: na simulação as vagas reais não mudam,
    // então as vagas "do exercício" são as reais menos estas.
    long countBySimulacaoTrueAndAbrigoChegadaIdAndDataHoraSaidaAbrigoIsNull(Integer abrigoId);
}
