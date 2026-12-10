package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservas_pendentes")
class ReservaPendente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "proposito_id", nullable = false)
    private Long propositoId;

    @Column(name = "valor_reservado", nullable = false, precision = 19, scale = 2)
    private BigDecimal valorReservado;

    protected ReservaPendente() {
    }

    ReservaPendente(Long usuarioId, ReservaPendenteRequest request) {
        this.usuarioId = usuarioId;
        atualizar(request);
    }

    void atualizar(ReservaPendenteRequest request) {
        propositoId = request.propositoId();
        valorReservado = request.valorReservado().setScale(2);
    }

    ReservaPendenteResponse paraResposta() {
        return new ReservaPendenteResponse(id, propositoId, valorReservado.toPlainString());
    }
}
