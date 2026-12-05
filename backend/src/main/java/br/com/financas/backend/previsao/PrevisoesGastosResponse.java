package br.com.financas.backend.previsao;

import java.util.List;

public record PrevisoesGastosResponse(List<PrevisaoGastoResponse> itens, String totalEstimado,
        List<TotalPorCategoria> totaisPorCategoria, List<TotalPorGrupoOrcamentario> totaisPorGrupoOrcamentario) {

    public record TotalPorCategoria(Long categoriaId, String nome, String totalEstimado) {
    }

    public record TotalPorGrupoOrcamentario(Long grupoOrcamentarioId, String nome, String totalEstimado) {
    }
}
