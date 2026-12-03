package br.com.gestaorisco.api.model;

import java.time.LocalDateTime;

import br.com.gestaorisco.api.model.enums.Perfil;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    @EqualsAndHashCode.Include
    private Integer id;

    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    /** Somente dígitos (11). Nulo para quem entrou pelo Google (script 13). */
    @Column(name = "cpf", unique = true, columnDefinition = "CHAR(11)")
    private String cpf;

    /** Nulo para quem entrou pelo Google. */
    @Column(name = "telefone", length = 15)
    private String telefone;

    @Column(name = "email", nullable = false, unique = true, length = 254)
    private String email;

    /** Hash BCrypt. Nunca expor em DTO de saída. Nulo para quem só entra pelo Google. */
    @Column(name = "senha_hash", length = 255)
    private String senhaHash;

    /** Identificador fixo da conta Google (claim sub). O e-mail pode mudar; o sub, não. */
    @Column(name = "google_sub", unique = true, length = 64)
    private String googleSub;

    @Enumerated(EnumType.STRING)
    @Column(name = "perfil", nullable = false, length = 10)
    private Perfil perfil = Perfil.CIDADAO;

    /** Participando da simulação do simpósio agora: a posição passa a ser a da faculdade (script 14). */
    @Column(name = "modo_simulacao", nullable = false, columnDefinition = "BOOLEAN")
    private boolean modoSimulacao;

    /**
     * Última troca de senha (UTC). Tokens emitidos antes disso deixam de valer (script 15).
     * Nulo enquanto a senha nunca foi trocada.
     */
    @Column(name = "senha_alterada_em")
    private LocalDateTime senhaAlteradaEm;

    /** Obrigatório quando o perfil é AGENTE (regra validada no service). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_orgao")
    private OrgaoResponsavel orgao;
}
