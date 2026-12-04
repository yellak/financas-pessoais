package br.com.financas.backend.previsao;

public record PrevisaoGastoResponse(Long id, String descricao, Long categoriaId, String categoriaNome,
        String valorEstimado) {

    static PrevisaoGastoResponse de(PrevisaoGasto previsao) {
        var categoria = previsao.getCategoria();
        return new PrevisaoGastoResponse(previsao.getId(), previsao.getDescricao(), categoria.getId(),
                categoria.getNome(), previsao.getValorEstimado().toPlainString());
    }
}
