package br.com.financas.backend.orcamento;

import java.math.BigDecimal;

import br.com.financas.backend.categoria.Categoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "orcamento_entradas")
class OrcamentoEntrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "orcamento_id", nullable = false, updatable = false)
    private Long orcamentoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valor;

    protected OrcamentoEntrada() {
    }

    OrcamentoEntrada(Long usuarioId, Long orcamentoId, Categoria categoria, BigDecimal valor) {
        this.usuarioId = usuarioId;
        this.orcamentoId = orcamentoId;
        atualizar(categoria, valor);
    }

    void atualizar(Categoria categoria, BigDecimal valor) {
        this.categoria = categoria;
        this.valor = valor.setScale(2);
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

    BigDecimal getValor() {
        return valor;
    }
}
