package br.com.financas.backend.distribuicao;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record DistribuicaoGastoRequest(
        @NotBlank(message = "{distribuicao.gasto.nome.obrigatorio}")
        @Size(max = 100, message = "{distribuicao.gasto.nome.tamanho}")
        @Pattern(regexp = "[^\\u0000]*", message = "{distribuicao.gasto.nome.invalido}")
        String nome,
        @NotNull(message = "{distribuicao.gasto.valor.obrigatorio}")
        @PositiveOrZero(message = "{distribuicao.valor.naoNegativo}")
        @DecimalMax(value = "99999999999999999.99", message = "{distribuicao.valor.maximo}")
        @Digits(integer = 17, fraction = 2, message = "{distribuicao.valor.formato}")
        BigDecimal valor) {

    public DistribuicaoGastoRequest {
        nome = nome == null ? null : nome.strip();
    }
}
