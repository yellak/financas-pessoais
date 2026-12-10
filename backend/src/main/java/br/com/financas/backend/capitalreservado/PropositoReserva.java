package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "propositos_reserva")
class PropositoReserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "valor_estimado", precision = 19, scale = 2)
    private BigDecimal valorEstimado;

    @Column(name = "valor_reservado", nullable = false, updatable = false, precision = 40, scale = 2)
    private BigDecimal valorReservado;

    @Enumerated(EnumType.STRING)
    @Column(name = "local_reserva", nullable = false, length = 20)
    private LocalReserva localReserva;

    protected PropositoReserva() {
    }

    PropositoReserva(Long usuarioId, PropositoReservaRequest request) {
        this.usuarioId = usuarioId;
        var saldoInicial = request.valorReservado();
        this.valorReservado = (saldoInicial == null ? BigDecimal.ZERO : saldoInicial).setScale(2);
        atualizar(request);
    }

    void atualizar(PropositoReservaRequest request) {
        nome = request.nome();
        valorEstimado = request.valorEstimado() == null ? null : request.valorEstimado().setScale(2);
        localReserva = request.localReserva();
    }

    boolean temSaldoPositivo() {
        return valorReservado.signum() > 0;
    }

    PropositoReservaResponse paraResposta() {
        return new PropositoReservaResponse(id, nome, valorEstimado == null ? null : valorEstimado.toPlainString(),
                valorReservado.toPlainString(), localReserva);
    }
}
