package br.com.gestaorisco.api.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import br.com.gestaorisco.api.model.enums.StatusPedido;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pedido_ajuda")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class PedidoAjuda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido")
    @EqualsAndHashCode.Include
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_usuario", nullable = false)
    private Usuario usuario;

    /** Opcional: quem pede socorro pode estar fora de uma área cadastrada. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_area_risco")
    private AreaRisco areaRisco;

    /** Cidade do pedido: a da área de risco ou, sem área, a cidade informada pelo morador (script 09). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_localidade")
    private Localidade localidade;

    @Column(name = "descricao", nullable = false, length = 1000)
    private String descricao;

    @Column(name = "data_hora_solicitacao", nullable = false)
    private LocalDateTime dataHoraSolicitacao;

    @Column(name = "data_hora_atendimento")
    private LocalDateTime dataHoraAtendimento;

    /** Conclusão ou cancelamento. */
    @Column(name = "data_hora_encerramento")
    private LocalDateTime dataHoraEncerramento;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private StatusPedido status = StatusPedido.ABERTO;

    /** WGS84. Preenchida junto com longitude ou ambas nulas. */
    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    /** Feito durante a simulação do simpósio: só aparece para quem está nela (script 14). */
    @Column(name = "simulacao", nullable = false, columnDefinition = "BOOLEAN")
    private boolean simulacao;

    // ---- confirmação de chegada (script 16) ----

    /** Resposta do morador depois da conclusão; nula = ainda não respondeu. Só uma por pedido. */
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_chegada", length = 15)
    private SituacaoChegada situacaoChegada;

    /** Abrigo onde o morador confirmou que chegou (só com situacaoChegada = ABRIGO). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_abrigo_chegada")
    private Abrigo abrigoChegada;

    @Column(name = "data_hora_chegada")
    private LocalDateTime dataHoraChegada;

    /** Quando o morador saiu do abrigo e a vaga voltou a ficar livre. */
    @Column(name = "data_hora_saida_abrigo")
    private LocalDateTime dataHoraSaidaAbrigo;

    /** Pedido concluído que este continua ("ainda preciso de ajuda"). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_pedido_origem")
    private PedidoAjuda pedidoOrigem;

    /** Está ocupando uma vaga de abrigo agora? */
    public boolean estaNoAbrigo() {
        return abrigoChegada != null && dataHoraSaidaAbrigo == null;
    }

    @PrePersist
    void prePersist() {
        if (dataHoraSolicitacao == null) {
            dataHoraSolicitacao = LocalDateTime.now();
        }
    }
}
