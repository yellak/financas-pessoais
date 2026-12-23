package br.com.financas.backend.distribuicao;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "distribuicoes_valor")
class DistribuicaoValor {

    @Id
    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "valor_distribuir", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorDistribuir = BigDecimal.ZERO.setScale(2);

    @Column(name = "considerar_dizimo", nullable = false)
    private boolean considerarDizimo;

    protected DistribuicaoValor() {
    }

    DistribuicaoValor(Long usuarioId) {
        this.usuarioId = usuarioId;
    }

    void atualizar(DistribuicaoValorRequest request) {
        valorDistribuir = request.valorDistribuir().setScale(2);
        considerarDizimo = request.considerarDizimo();
    }

    BigDecimal getValorDistribuir() {
        return valorDistribuir;
    }

    boolean isConsiderarDizimo() {
        return considerarDizimo;
    }
}
