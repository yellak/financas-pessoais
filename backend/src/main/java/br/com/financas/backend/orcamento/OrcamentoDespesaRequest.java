package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record OrcamentoDespesaRequest(
        @Positive(message = "{orcamento.categoria.invalida}")
        Long categoriaId,
        @Positive(message = "{orcamento.despesa.grupo.invalido}")
        Long grupoOrcamentarioId,
        @NotNull(message = "{orcamento.despesa.tipo.obrigatorio}")
        TipoDespesaOrcamento tipo,
        @PositiveOrZero(message = "{orcamento.valor.naoNegativo}")
        @DecimalMax(value = "99999999999999999.99", message = "{orcamento.valor.formato}")
        @Digits(integer = 17, fraction = 2, message = "{orcamento.valor.formato}")
        BigDecimal valorInformado,
        @PositiveOrZero(message = "{orcamento.percentual.naoNegativo}")
        @DecimalMax(value = "99999999999999999.999999", message = "{orcamento.percentual.formato}")
        @Digits(integer = 17, fraction = 6, message = "{orcamento.percentual.formato}")
        BigDecimal percentualInformado,
        List<@NotNull(message = "{orcamento.despesa.item.obrigatorio}") @Valid Item> itens) {

    @AssertTrue(message = "{orcamento.despesa.classificacao.exclusiva}")
    public boolean isClassificacaoValida() {
        return (categoriaId == null) != (grupoOrcamentarioId == null);
    }

    @AssertTrue(message = "{orcamento.despesa.camposIncompativeis}")
    public boolean isComposicaoValida() {
        if (tipo == null) {
            return true;
        }
        return switch (tipo) {
            case FIXO -> valorInformado != null && percentualInformado == null && itens == null;
            case PARCELA -> (valorInformado == null) != (percentualInformado == null) && itens == null;
            case LISTA_VALORES -> valorInformado == null && percentualInformado == null && itens != null;
        };
    }

    public record Item(
            @NotNull(message = "{orcamento.valor.obrigatorio}")
            @PositiveOrZero(message = "{orcamento.valor.naoNegativo}")
            @DecimalMax(value = "99999999999999999.99", message = "{orcamento.valor.formato}")
            @Digits(integer = 17, fraction = 2, message = "{orcamento.valor.formato}")
            BigDecimal valor,
            @NotNull(message = "{orcamento.despesa.comentario.obrigatorio}")
            @Size(max = 500, message = "{orcamento.despesa.comentario.tamanho}")
            @Pattern(regexp = "[^\\x00]*", message = "{orcamento.despesa.comentario.invalido}")
            String comentario) {
    }
}
