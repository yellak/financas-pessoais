package br.com.financas.backend.grupo;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UniqueElements;

public record GrupoOrcamentarioRequest(
        @NotBlank(message = "{grupoOrcamentario.nome.obrigatorio}")
        @Size(max = 100, message = "{grupoOrcamentario.nome.tamanho}")
        String nome,
        @NotNull(message = "{grupoOrcamentario.categorias.obrigatorias}")
        @UniqueElements(message = "{grupoOrcamentario.categorias.repetidas}")
        List<@NotNull(message = "{grupoOrcamentario.categorias.idInvalido}")
                @Positive(message = "{grupoOrcamentario.categorias.idInvalido}") Long> categoriaIds) {

    public GrupoOrcamentarioRequest {
        nome = nome == null ? null : nome.strip();
    }
}
