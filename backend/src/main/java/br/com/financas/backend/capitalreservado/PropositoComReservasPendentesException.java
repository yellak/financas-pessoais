package br.com.financas.backend.capitalreservado;

public class PropositoComReservasPendentesException extends RuntimeException {

    private final Long id;

    PropositoComReservasPendentesException(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }
}
