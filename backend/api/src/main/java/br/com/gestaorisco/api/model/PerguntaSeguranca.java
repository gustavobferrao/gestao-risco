package br.com.gestaorisco.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Pergunta de segurança escrita pelo usuário para recuperar a senha (script 15). */
@Entity
@Table(name = "pergunta_seguranca")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class PerguntaSeguranca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pergunta")
    @EqualsAndHashCode.Include
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_usuario", nullable = false)
    private Usuario usuario;

    /** 1, 2 ou 3. */
    @Column(name = "ordem", nullable = false, columnDefinition = "TINYINT")
    private int ordem;

    @Column(name = "pergunta", nullable = false, length = 150)
    private String pergunta;

    /** Hash BCrypt da resposta normalizada. Nunca expor. */
    @Column(name = "resposta_hash", nullable = false, length = 255)
    private String respostaHash;
}
