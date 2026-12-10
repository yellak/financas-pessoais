package br.com.financas.backend.grupo;

import java.util.Comparator;
import java.util.List;

import br.com.financas.backend.categoria.Categoria;

public record GrupoOrcamentarioResponse(Long id, String nome, List<CategoriaVinculada> categorias) {

    static GrupoOrcamentarioResponse de(GrupoOrcamentario grupo) {
        var categorias = grupo.getCategorias().stream()
                .sorted(Comparator.comparing(Categoria::getNome).thenComparing(Categoria::getId))
                .map(categoria -> new CategoriaVinculada(categoria.getId(), categoria.getNome(), categoria.isAtiva()))
                .toList();
        return new GrupoOrcamentarioResponse(grupo.getId(), grupo.getNome(), categorias);
    }

    public record CategoriaVinculada(Long id, String nome, boolean ativa) {
    }
}
