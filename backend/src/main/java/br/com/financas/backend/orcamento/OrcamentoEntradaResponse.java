package br.com.financas.backend.orcamento;

public record OrcamentoEntradaResponse(Long id, Long categoriaId, String categoriaNome, String valor) {

    static OrcamentoEntradaResponse de(OrcamentoEntrada entrada) {
        var categoria = entrada.getCategoria();
        return new OrcamentoEntradaResponse(entrada.getId(), categoria.getId(), categoria.getNome(),
                entrada.getValor().toPlainString());
    }
}
