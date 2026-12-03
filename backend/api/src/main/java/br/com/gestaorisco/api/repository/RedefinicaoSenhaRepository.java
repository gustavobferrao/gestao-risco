package br.com.gestaorisco.api.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.RedefinicaoSenha;
import br.com.gestaorisco.api.model.Usuario;

public interface RedefinicaoSenhaRepository extends JpaRepository<RedefinicaoSenha, Integer> {

    // O link chega com o token; aqui se procura pelo hash dele.
    Optional<RedefinicaoSenha> findByTokenHash(String tokenHash);

    // Limite por usuário: quantos pedidos ele fez desde um instante.
    long countByUsuarioAndCriadoEmAfter(Usuario usuario, LocalDateTime desde);

    // Limite geral (protege a cota diária do provedor de e-mail).
    long countByCriadoEmAfter(LocalDateTime desde);

    // Um pedido novo, ou a troca da senha, invalida os links anteriores do usuário.
    @Modifying
    @Query("update RedefinicaoSenha r set r.usadoEm = :agora where r.usuario = :usuario and r.usadoEm is null")
    int invalidarAbertos(@Param("usuario") Usuario usuario, @Param("agora") LocalDateTime agora);
}
