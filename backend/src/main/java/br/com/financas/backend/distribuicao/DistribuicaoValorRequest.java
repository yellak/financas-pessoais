package br.com.financas.backend.distribuicao;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record DistribuicaoValorRequest(
        @NotNull(message = "{distribuicao.valorDistribuir.obrigatorio}")
        @PositiveOrZero(message = "{distribuicao.valor.naoNegativo}")
        @DecimalMax(value = "99999999999999999.99", message = "{distribuicao.valor.maximo}")
        @Digits(integer = 17, fraction = 2, message = "{distribuicao.valor.formato}")
        BigDecimal valorDistribuir,
        @NotNull(message = "{distribuicao.considerarDizimo.obrigatorio}")
        Boolean considerarDizimo) {
}
