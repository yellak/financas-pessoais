package br.com.financas.backend.previsao;

import java.util.List;

public record PrevisoesGastosResponse(List<PrevisaoGastoResponse> itens, String totalEstimado,
        List<TotalPorCategoria> totaisPorCategoria) {

    public record TotalPorCategoria(Long categoriaId, String nome, String totalEstimado) {
    }
}
