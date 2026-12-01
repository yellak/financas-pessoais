package br.com.financas.backend.transacao;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "saldos_iniciais")
public class SaldoInicial {

    @Id
    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false, precision = 40, scale = 2)
    private BigDecimal valor;

    protected SaldoInicial() {
    }

    public BigDecimal getValor() {
        return valor;
    }
}
