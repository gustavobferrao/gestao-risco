package br.com.gestaorisco.api.model;

import java.math.BigDecimal;

import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.TipoAbrigo;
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
@Table(name = "abrigo")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Abrigo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_abrigo")
    @EqualsAndHashCode.Include
    private Integer id;

    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    /** Nula enquanto o abrigo é candidato: o agente informa ao confirmar. */
    @Column(name = "capacidade_total")
    private Integer capacidadeTotal;

    /** Sempre entre 0 e {@link #capacidadeTotal} (CHECK no banco). */
    @Column(name = "vagas_disponiveis")
    private Integer vagasDisponiveis;

    @Column(name = "telefone", length = 15)
    private String telefone;

    @Column(name = "logradouro", length = 150)
    private String logradouro;

    @Column(name = "bairro", length = 100)
    private String bairro;

    /** Pode faltar nos candidatos vindos do OpenStreetMap. */
    @Column(name = "cep", columnDefinition = "CHAR(8)")
    private String cep;

    /** WGS84. Preenchida junto com longitude ou ambas nulas. */
    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    /** Cidade do abrigo (sempre uma cidade atendida). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_localidade")
    private Localidade localidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10)
    private SituacaoAbrigo situacao = SituacaoAbrigo.ATIVO;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoAbrigo tipo = TipoAbrigo.ABRIGO;

    /** De onde veio o registro (ex.: "OpenStreetMap"); nulo = cadastro do próprio SafeZone. */
    @Column(name = "fonte", length = 60)
    private String fonte;
}
