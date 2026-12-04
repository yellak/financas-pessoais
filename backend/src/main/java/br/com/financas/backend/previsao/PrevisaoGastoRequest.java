package br.com.financas.backend.previsao;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record PrevisaoGastoRequest(
        @NotNull(message = "{previsao.categoria.obrigatoria}")
        @Positive(message = "{previsao.categoria.invalida}")
        Long categoriaId,
        @NotBlank(message = "{previsao.descricao.obrigatoria}")
        @Size(max = 500, message = "{previsao.descricao.tamanho}")
        String descricao,
        @NotNull(message = "{previsao.valorEstimado.obrigatorio}")
        @PositiveOrZero(message = "{previsao.valorEstimado.naoNegativo}")
        @DecimalMax(value = "99999999999999999.99", message = "{previsao.valorEstimado.maximo}")
        @Digits(integer = 17, fraction = 2, message = "{previsao.valorEstimado.formato}")
        BigDecimal valorEstimado) {

    public PrevisaoGastoRequest {
        descricao = descricao == null ? null : descricao.strip();
    }
}
