package br.com.financas.backend.transacao;

public class TransacaoNaoEncontradaException extends RuntimeException {

    private final Long id;

    public TransacaoNaoEncontradaException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
