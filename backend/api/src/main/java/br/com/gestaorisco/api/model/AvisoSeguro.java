package br.com.gestaorisco.api.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Aviso de "estou seguro" de um morador (script 10). */
@Entity
@Table(name = "aviso_seguro")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class AvisoSeguro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_aviso")
    @EqualsAndHashCode.Include
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_usuario", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_localidade")
    private Localidade localidade;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_area_risco")
    private AreaRisco areaRisco;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_alerta")
    private Alerta alerta;

    @Column(name = "mensagem", length = 500)
    private String mensagem;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    /** Feito durante a simulação do simpósio: só aparece para quem está nela (script 14). */
    @Column(name = "simulacao", nullable = false, columnDefinition = "BOOLEAN")
    private boolean simulacao;

    @PrePersist
    void antesDeSalvar() {
        if (dataHora == null) dataHora = LocalDateTime.now();
    }
}
