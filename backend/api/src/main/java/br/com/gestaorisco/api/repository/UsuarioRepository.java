package br.com.gestaorisco.api.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    // Busca usuário pelo e-mail.
    Optional<Usuario> findByEmail(String email);

    // Busca usuário pela conta Google (claim sub do ID token).
    Optional<Usuario> findByGoogleSub(String googleSub);

    // Verifica se já existe usuário com o e-mail informado.
    boolean existsByEmail(String email);

    // Verifica se já existe usuário com o CPF informado.
    boolean existsByCpf(String cpf);

    // Última troca de senha (nulo se nunca trocou ou se o usuário não existe).
    @Query("select u.senhaAlteradaEm from Usuario u where u.id = :id")
    LocalDateTime buscarSenhaAlteradaEm(@Param("id") Integer id);
}
