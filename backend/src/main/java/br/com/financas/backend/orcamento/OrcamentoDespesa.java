package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.grupo.GrupoOrcamentario;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orcamento_despesas")
class OrcamentoDespesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "orcamento_id", nullable = false, updatable = false)
    private Long orcamentoId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grupo_orcamentario_id")
    private GrupoOrcamentario grupoOrcamentario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TipoDespesaOrcamento tipo;

    @Column(name = "valor_informado", precision = 19, scale = 2)
    private BigDecimal valorInformado;

    @Column(name = "percentual_informado", precision = 23, scale = 6)
    private BigDecimal percentualInformado;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Item> itens;

    protected OrcamentoDespesa() {
    }

    OrcamentoDespesa(Long usuarioId, Long orcamentoId, Categoria categoria, GrupoOrcamentario grupo,
            OrcamentoDespesaRequest request) {
        this.usuarioId = usuarioId;
        this.orcamentoId = orcamentoId;
        atualizar(categoria, grupo, request);
    }

    void atualizar(Categoria categoria, GrupoOrcamentario grupo, OrcamentoDespesaRequest request) {
        this.categoria = categoria;
        this.grupoOrcamentario = grupo;
        tipo = request.tipo();
        valorInformado = request.valorInformado() == null ? null : request.valorInformado().setScale(2);
        percentualInformado = request.percentualInformado();
        itens = request.itens() == null ? null : request.itens().stream()
                .map(item -> new Item(item.valor().setScale(2), item.comentario()))
                .toList();
    }

    BigDecimal calcularValor(BigDecimal totalEntradas) {
        return switch (tipo) {
            case FIXO -> valorInformado;
            case PARCELA -> valorInformado != null ? valorInformado
                    : totalEntradas.multiply(percentualInformado).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
            case LISTA_VALORES -> itens.stream().map(Item::valor).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        };
    }

    BigDecimal calcularPercentual(BigDecimal totalEntradas) {
        if (tipo != TipoDespesaOrcamento.PARCELA) {
            return null;
        }
        if (percentualInformado != null) {
            return percentualInformado;
        }
        return totalEntradas.signum() == 0 ? null
                : valorInformado.movePointRight(2).divide(totalEntradas, 6, RoundingMode.HALF_UP);
    }

    Long getId() {
        return id;
    }

    Long getOrcamentoId() {
        return orcamentoId;
    }

    Categoria getCategoria() {
        return categoria;
    }

    GrupoOrcamentario getGrupoOrcamentario() {
        return grupoOrcamentario;
    }

    TipoDespesaOrcamento getTipo() {
        return tipo;
    }

    BigDecimal getValorInformado() {
        return valorInformado;
    }

    BigDecimal getPercentualInformado() {
        return percentualInformado;
    }

    List<Item> getItens() {
        return itens;
    }

    record Item(BigDecimal valor, String comentario) {
    }
}
