package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TransacaoRequest(
        @NotNull(message = "{transacao.data.obrigatoria}")
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "uuuu-MM-dd", lenient = OptBoolean.FALSE)
        LocalDate data,
        @NotNull(message = "{transacao.categoria.obrigatoria}")
        @Positive(message = "{transacao.categoria.invalida}")
        Long categoriaId,
        @NotBlank(message = "{transacao.descricao.obrigatoria}")
        @Size(max = 500, message = "{transacao.descricao.tamanho}")
        String descricao,
        @NotNull(message = "{transacao.valor.obrigatorio}")
        @Digits(integer = 17, fraction = 2, message = "{transacao.valor.formato}")
        BigDecimal valor) {

    public TransacaoRequest {
        descricao = descricao == null ? null : descricao.strip();
    }

    @AssertTrue(message = "{transacao.valor.zero}")
    @JsonIgnore
    public boolean isValorDiferenteDeZero() {
        return valor == null || valor.signum() != 0;
    }
}
