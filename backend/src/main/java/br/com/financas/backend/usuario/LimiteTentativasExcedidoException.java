package br.com.financas.backend.usuario;

public class LimiteTentativasExcedidoException extends RuntimeException {

    private final long segundos;

    LimiteTentativasExcedidoException(long segundos) {
        this.segundos = segundos;
    }

    public long getSegundos() {
        return segundos;
    }
}
