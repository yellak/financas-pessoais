package br.com.financas.backend.distribuicao;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "distribuicao_gastos")
class DistribuicaoGasto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valor;

    protected DistribuicaoGasto() {
    }

    DistribuicaoGasto(Long usuarioId, DistribuicaoGastoRequest request) {
        this.usuarioId = usuarioId;
        atualizar(request);
    }

    void atualizar(DistribuicaoGastoRequest request) {
        nome = request.nome();
        valor = request.valor().setScale(2);
    }

    Long getId() {
        return id;
    }

    String getNome() {
        return nome;
    }

    BigDecimal getValor() {
        return valor;
    }
}
