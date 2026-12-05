package br.com.financas.backend.previsao;

public record PrevisaoGastoResponse(Long id, String descricao, Long categoriaId, String categoriaNome,
        Long grupoOrcamentarioId, String grupoOrcamentarioNome, String valorEstimado) {

    static PrevisaoGastoResponse de(PrevisaoGasto previsao) {
        var categoria = previsao.getCategoria();
        var grupo = previsao.getGrupoOrcamentario();
        return new PrevisaoGastoResponse(previsao.getId(), previsao.getDescricao(),
                categoria == null ? null : categoria.getId(), categoria == null ? null : categoria.getNome(),
                grupo == null ? null : grupo.getId(), grupo == null ? null : grupo.getNome(),
                previsao.getValorEstimado().toPlainString());
    }
}
