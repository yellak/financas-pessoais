package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public record ValorEsperadoRequest(
        @NotNull(message = "{capitalReservado.valorEsperado.obrigatorio}")
        @Digits(integer = 17, fraction = 2, message = "{capitalReservado.valor.formato}")
        BigDecimal valorEsperado) {
}
