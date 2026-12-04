package br.com.financas.backend.previsao;

public class PrevisaoGastoNaoEncontradaException extends RuntimeException {

    private final Long id;

    PrevisaoGastoNaoEncontradaException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
