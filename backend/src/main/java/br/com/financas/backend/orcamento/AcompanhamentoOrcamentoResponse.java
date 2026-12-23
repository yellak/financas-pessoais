package br.com.financas.backend.orcamento;

import java.util.List;

public record AcompanhamentoOrcamentoResponse(String competencia, Long orcamentoId, List<Item> itens) {

    public record Item(Classificacao classificacao, String previsto, String realizado,
            String percentualUtilizado, boolean excedido) {
    }

    public record Classificacao(Tipo tipo, Long id, String nome) {
    }

    public enum Tipo {
        CATEGORIA, GRUPO_ORCAMENTARIO
    }
}
