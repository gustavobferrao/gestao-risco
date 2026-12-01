package br.com.gestaorisco.api.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.enums.StatusPedido;

public interface PedidoAjudaRepository extends JpaRepository<PedidoAjuda, Integer> {

    // Lista os pedidos de um usuário, mais recentes primeiro.
    List<PedidoAjuda> findByUsuarioIdOrderByDataHoraSolicitacaoDesc(Integer usuarioId);

    // Fila do agente: pedidos com um dos status, da cidade e da área (filtros opcionais),
    // mais antigos primeiro.
    @Query("""
        select p from PedidoAjuda p
        left join p.localidade l
        left join p.areaRisco a
        where p.status in :status
          and (:ibge is null or l.codigoIbge = :ibge)
          and (:areaId is null or a.id = :areaId)
        order by p.dataHoraSolicitacao asc
        """)
    List<PedidoAjuda> fila(@Param("status") Collection<StatusPedido> status,
                           @Param("ibge") String ibge,
                           @Param("areaId") Integer areaId);
}
