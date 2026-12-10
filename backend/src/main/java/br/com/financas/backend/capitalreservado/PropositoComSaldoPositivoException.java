package br.com.financas.backend.capitalreservado;

public class PropositoComSaldoPositivoException extends RuntimeException {

    private final Long id;

    PropositoComSaldoPositivoException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
