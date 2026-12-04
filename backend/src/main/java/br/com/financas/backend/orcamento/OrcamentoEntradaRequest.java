package br.com.financas.backend.orcamento;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record OrcamentoEntradaRequest(
        @NotNull(message = "{orcamento.categoria.obrigatoria}")
        @Positive(message = "{orcamento.categoria.invalida}")
        Long categoriaId,
        @NotNull(message = "{orcamento.valor.obrigatorio}")
        @PositiveOrZero(message = "{orcamento.valor.naoNegativo}")
        @DecimalMax(value = "99999999999999999.99", message = "{orcamento.valor.formato}")
        @Digits(integer = 17, fraction = 2, message = "{orcamento.valor.formato}")
        BigDecimal valor) {
}
