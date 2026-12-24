package br.com.financas.backend.orcamento;

public class OrcamentoNaoEncontradoException extends RuntimeException {

    private final Recurso recurso;
    private final Long id;

    OrcamentoNaoEncontradoException(Recurso recurso, Long id) {
        this.recurso = recurso;
        this.id = id;
    }

    public Recurso getRecurso() {
        return recurso;
    }

    public Long getId() {
        return id;
    }

    public enum Recurso {
        ORCAMENTO, ENTRADA, DESPESA, CLASSIFICACAO
    }
}
