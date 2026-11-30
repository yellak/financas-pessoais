package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;

public record FiltroTransacoes(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
        @Positive(message = "{transacao.categoria.invalida}") Long categoriaId,
        @Size(max = 500, message = "{transacao.descricao.tamanho}") String descricao,
        OperadorValor operadorValor,
        @Digits(integer = 17, fraction = 2, message = "{transacao.valor.formato}") BigDecimal valor,
        @Digits(integer = 17, fraction = 2, message = "{transacao.valor.formato}") BigDecimal valorFinal,
        @Min(value = 0, message = "{transacao.extrato.pagina.minima}") Integer pagina,
        @Min(value = 1, message = "{transacao.extrato.tamanho.minimo}")
        @Max(value = 100, message = "{transacao.extrato.tamanho.maximo}") Integer tamanho,
        CampoOrdenacao ordenarPor,
        Sort.Direction direcao) {

    public FiltroTransacoes {
        descricao = "".equals(descricao) ? null : descricao;
        pagina = pagina == null ? 0 : pagina;
        tamanho = tamanho == null ? 20 : tamanho;
        ordenarPor = ordenarPor == null ? CampoOrdenacao.DATA : ordenarPor;
        if (direcao == null) {
            direcao = ordenarPor == CampoOrdenacao.DATA ? Sort.Direction.DESC : Sort.Direction.ASC;
        }
    }

    @AssertTrue(message = "{transacao.extrato.periodo.invalido}")
    public boolean isPeriodoValido() {
        return dataInicio == null || dataFim == null || !dataInicio.isAfter(dataFim);
    }

    @AssertTrue(message = "{transacao.extrato.filtroValor.invalido}")
    public boolean isFiltroValorValido() {
        if (operadorValor == null) {
            return valor == null && valorFinal == null;
        }
        if (operadorValor == OperadorValor.ENTRE) {
            return valor != null && valorFinal != null && valor.compareTo(valorFinal) <= 0;
        }
        return valor != null && valorFinal == null;
    }

    @AssertTrue(message = "{transacao.extrato.pagina.limite}")
    public boolean isPaginacaoValida() {
        return (long) pagina * tamanho <= Integer.MAX_VALUE;
    }

    public enum OperadorValor {
        MENOR, MAIOR, IGUAL, ENTRE
    }

    public enum CampoOrdenacao {
        DATA, CATEGORIA, DESCRICAO, VALOR
    }
}
