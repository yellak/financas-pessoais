package br.com.financas.backend.orcamento;

import java.util.List;

public record OrcamentoMensalResponse(Long id, String competencia, String totalEntradas, String totalDespesas,
        String saldoPrevisto, List<OrcamentoEntradaResponse> entradas, List<OrcamentoDespesaResponse> despesas) {

    public record Resumo(Long id, String competencia, String totalEntradas, String totalDespesas,
            String saldoPrevisto) {
    }

    public record Importacao(int quantidadeImportada, OrcamentoMensalResponse orcamento) {
    }
}
