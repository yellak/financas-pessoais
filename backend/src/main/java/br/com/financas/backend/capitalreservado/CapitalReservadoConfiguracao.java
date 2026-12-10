package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "capital_reservado_configuracoes")
class CapitalReservadoConfiguracao {

    @Id
    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "valor_esperado", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorEsperado;

    protected CapitalReservadoConfiguracao() {
    }
}
