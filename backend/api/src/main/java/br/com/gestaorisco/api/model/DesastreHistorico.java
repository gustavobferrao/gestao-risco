package br.com.gestaorisco.api.model;

import java.time.LocalDate;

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

/**
 * Desastre já registrado na cidade (Atlas Digital de Desastres no Brasil, 1991 a 2025).
 * Só leitura: os registros vêm do script 07.
 */
@Entity
@Table(name = "desastre_historico")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DesastreHistorico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_desastre")
    @EqualsAndHashCode.Include
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_localidade", nullable = false)
    private Localidade localidade;

    @Column(name = "data_evento", nullable = false)
    private LocalDate dataEvento;

    /** Tipologia do Atlas: Enxurradas, Movimento de Massa, Inundações etc. */
    @Column(name = "tipo", nullable = false, length = 60)
    private String tipo;

    @Column(name = "mortos", nullable = false)
    private Integer mortos;

    @Column(name = "desabrigados", nullable = false)
    private Integer desabrigados;

    @Column(name = "desalojados", nullable = false)
    private Integer desalojados;

    @Column(name = "fonte", nullable = false, length = 60)
    private String fonte;
}
