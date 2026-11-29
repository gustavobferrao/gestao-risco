package br.com.gestaorisco.api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.gestaorisco.api.model.DesastreHistorico;

public interface DesastreHistoricoRepository extends JpaRepository<DesastreHistorico, Integer> {

    // poucas centenas por cidade: o service agrega em memória
    List<DesastreHistorico> findByLocalidadeIdOrderByDataEvento(Integer localidadeId);
}
