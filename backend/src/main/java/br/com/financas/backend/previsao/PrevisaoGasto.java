package br.com.financas.backend.previsao;

import java.math.BigDecimal;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.grupo.GrupoOrcamentario;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grupo_orcamentario_id")
    private GrupoOrcamentario grupoOrcamentario;

    @Column(nullable = false, length = 500)
    private String descricao;

    @Column(name = "valor_estimado", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorEstimado;

    protected PrevisaoGasto() {
    }

    PrevisaoGasto(Long usuarioId, Categoria categoria, GrupoOrcamentario grupo, PrevisaoGastoRequest request) {
        this.usuarioId = usuarioId;
        atualizar(categoria, grupo, request);
    }

    void atualizar(Categoria categoria, GrupoOrcamentario grupo, PrevisaoGastoRequest request) {
        this.categoria = categoria;
        this.grupoOrcamentario = grupo;
        this.descricao = request.descricao();
        this.valorEstimado = request.valorEstimado().setScale(2);
    }

    Long getId() {
        return id;
    }

    Categoria getCategoria() {
        return categoria;
    }

    GrupoOrcamentario getGrupoOrcamentario() {
        return grupoOrcamentario;
    }

    String getDescricao() {
        return descricao;
    }

    BigDecimal getValorEstimado() {
        return valorEstimado;
    }
}
