package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReservaPendenteRequest(
        @NotNull(message = "{capitalReservado.reserva.proposito.obrigatorio}")
        @Positive(message = "{capitalReservado.reserva.proposito.invalido}")
        Long propositoId,
        @NotNull(message = "{capitalReservado.reserva.valor.obrigatorio}")
        @Digits(integer = 17, fraction = 2, message = "{capitalReservado.valor.formato}")
        BigDecimal valorReservado) {

    @AssertTrue(message = "{capitalReservado.reserva.valor.zero}")
    @JsonIgnore
    public boolean isValorDiferenteDeZero() {
        return valorReservado == null || valorReservado.signum() != 0;
    }
}
