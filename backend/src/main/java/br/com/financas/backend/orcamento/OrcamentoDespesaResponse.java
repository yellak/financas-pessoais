package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.util.List;

public record OrcamentoDespesaResponse(Long id, Long categoriaId, String categoriaNome, TipoDespesaOrcamento tipo,
        String valor, String percentual, String valorInformado, String percentualInformado, List<Item> itens) {

    static OrcamentoDespesaResponse de(OrcamentoDespesa despesa, BigDecimal totalEntradas) {
        var categoria = despesa.getCategoria();
        var valorInformado = despesa.getValorInformado();
        List<Item> itens = despesa.getItens() == null ? null : despesa.getItens().stream()
                .map(item -> new Item(item.valor().setScale(2).toPlainString(), item.comentario()))
                .toList();
        return new OrcamentoDespesaResponse(despesa.getId(), categoria.getId(), categoria.getNome(), despesa.getTipo(),
                despesa.calcularValor(totalEntradas).toPlainString(), formatarPercentual(despesa.calcularPercentual(totalEntradas)),
                valorInformado == null ? null : valorInformado.toPlainString(),
                formatarPercentual(despesa.getPercentualInformado()), itens);
    }

    private static String formatarPercentual(BigDecimal percentual) {
        return percentual == null ? null : percentual.stripTrailingZeros().toPlainString();
    }

    public record Item(String valor, String comentario) {
    }
}
