package br.com.gestaorisco.api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.gestaorisco.api.model.PerguntaSeguranca;

public interface PerguntaSegurancaRepository extends JpaRepository<PerguntaSeguranca, Integer> {

    // As perguntas do usuário, na ordem em que ele escreveu.
    List<PerguntaSeguranca> findByUsuarioIdOrderByOrdem(Integer usuarioId);

    // Apaga as perguntas do usuário (antes de gravar as novas).
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PerguntaSeguranca p where p.usuario.id = :usuarioId")
    void apagarDoUsuario(@Param("usuarioId") Integer usuarioId);
}
