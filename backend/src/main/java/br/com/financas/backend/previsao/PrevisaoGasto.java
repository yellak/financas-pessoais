package br.com.financas.backend.previsao;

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
@Table(name = "previsoes_gastos")
class PrevisaoGasto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 500)
    private String descricao;

    @Column(name = "valor_estimado", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorEstimado;

    protected PrevisaoGasto() {
    }

    PrevisaoGasto(Long usuarioId, Categoria categoria, PrevisaoGastoRequest request) {
        this.usuarioId = usuarioId;
        atualizar(categoria, request);
    }

    void atualizar(Categoria categoria, PrevisaoGastoRequest request) {
        this.categoria = categoria;
        this.descricao = request.descricao();
        this.valorEstimado = request.valorEstimado().setScale(2);
    }

    Long getId() {
        return id;
    }

    Categoria getCategoria() {
        return categoria;
    }

    String getDescricao() {
        return descricao;
    }

    BigDecimal getValorEstimado() {
        return valorEstimado;
    }
}
