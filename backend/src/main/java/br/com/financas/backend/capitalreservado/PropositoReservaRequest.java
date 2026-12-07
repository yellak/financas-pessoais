package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record PropositoReservaRequest(
        @NotBlank(message = "{capitalReservado.proposito.nome.obrigatorio}")
        @Size(max = 100, message = "{capitalReservado.proposito.nome.tamanho}")
        @Pattern(regexp = "[^\\u0000]*", message = "{capitalReservado.proposito.nome.invalido}")
        String nome,
        @PositiveOrZero(message = "{capitalReservado.proposito.valorEstimado.naoNegativo}")
        @Digits(integer = 17, fraction = 2, message = "{capitalReservado.valor.formato}")
        BigDecimal valorEstimado,
        @NotNull(message = "{capitalReservado.proposito.local.obrigatorio}")
        LocalReserva localReserva,
        @Digits(integer = 17, fraction = 2, message = "{capitalReservado.valor.formato}")
        @Null(groups = Edicao.class, message = "{capitalReservado.proposito.valorReservado.somenteNaCriacao}")
        BigDecimal valorReservado) {

    public PropositoReservaRequest {
        nome = nome == null ? null : nome.strip();
    }

    public interface Edicao {
    }
}
