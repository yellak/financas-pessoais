package br.com.financas.backend.capitalreservado;

public class CapitalReservadoNaoEncontradoException extends RuntimeException {

    private final Recurso recurso;
    private final Long id;

    CapitalReservadoNaoEncontradoException(Recurso recurso, Long id) {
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
        PROPOSITO, RESERVA
    }
}
