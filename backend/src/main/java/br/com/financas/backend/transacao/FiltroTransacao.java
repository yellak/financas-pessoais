package br.com.financas.backend.transacao;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FiltroTransacao(
        @NotNull(message = "{transacao.filtro.campo.obrigatorio}") Campo campo,
        Boolean negar,
        @NotNull(message = "{transacao.filtro.operacao.obrigatoria}") Operacao operacao,
        @NotBlank(message = "{transacao.filtro.valor.obrigatorio}")
        @Size(max = 500, message = "{transacao.filtro.valor.tamanho}") String valor) {

    public FiltroTransacao {
        negar = Boolean.TRUE.equals(negar);
    }

    @AssertTrue(message = "{transacao.filtro.operacao.incompativel}")
    public boolean isOperacaoCompativel() {
        if (campo == null || operacao == null || operacao == Operacao.IGUAL) {
            return true;
        }
        boolean campoTexto = campo == Campo.DESCRICAO || campo == Campo.CATEGORIA || campo == Campo.GRUPO_ORCAMENTARIO;
        return campoTexto == (operacao == Operacao.CONTEM);
    }

    @AssertTrue(message = "{transacao.filtro.data.invalida}")
    public boolean isDataValida() {
        if (campo != Campo.DATA || valor == null || valor.isBlank()) {
            return true;
        }
        try {
            return valor.length() == 10 && LocalDate.parse(valor).getYear() > 0;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    @AssertTrue(message = "{transacao.filtro.numero.invalido}")
    public boolean isNumeroValido() {
        return campo != Campo.VALOR || valor == null || valor.isBlank()
                || valor.matches("[+-]?\\d{1,17}(?:\\.\\d{1,2})?");
    }

    public enum Campo {
        DATA, DESCRICAO, CATEGORIA, GRUPO_ORCAMENTARIO, VALOR
    }

    public enum Operacao {
        IGUAL, CONTEM, MAIOR, MENOR, MAIOR_OU_IGUAL, MENOR_OU_IGUAL
    }
}
