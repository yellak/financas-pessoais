package br.com.financas.backend.grupo;

public class GrupoOrcamentarioNaoEncontradoException extends RuntimeException {

    private final Long id;

    GrupoOrcamentarioNaoEncontradoException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
