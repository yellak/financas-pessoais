package br.com.financas.backend.distribuicao;

public class DistribuicaoGastoNaoEncontradoException extends RuntimeException {

    private final Long id;

    public DistribuicaoGastoNaoEncontradoException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
