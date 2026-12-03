package br.com.financas.backend.transacao;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Sort;

public record ConsultaTransacoes(
        @Min(value = 0, message = "{transacao.extrato.pagina.minima}") Integer pagina,
        @Min(value = 1, message = "{transacao.extrato.tamanho.minimo}")
        @Max(value = 100, message = "{transacao.extrato.tamanho.maximo}") Integer tamanho,
        CampoOrdenacao ordenarPor,
        Sort.Direction direcao,
        List<@Valid @NotNull(message = "{transacao.filtro.obrigatorio}") FiltroTransacao> filtros) {

    public ConsultaTransacoes {
        pagina = pagina == null ? 0 : pagina;
        tamanho = tamanho == null ? 20 : tamanho;
        ordenarPor = ordenarPor == null ? CampoOrdenacao.DATA : ordenarPor;
        if (direcao == null) {
            direcao = ordenarPor == CampoOrdenacao.DATA ? Sort.Direction.DESC : Sort.Direction.ASC;
        }
        filtros = filtros == null ? List.of() : filtros;
    }

    @AssertTrue(message = "{transacao.extrato.pagina.limite}")
    public boolean isPaginacaoValida() {
        return (long) pagina * tamanho <= Integer.MAX_VALUE;
    }

    public enum CampoOrdenacao {
        DATA, CATEGORIA, DESCRICAO, VALOR
    }
}
