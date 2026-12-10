package br.com.financas.backend.capitalreservado;

public record PropositoReservaResponse(Long id, String nome, String valorEstimado, String valorReservado,
        LocalReserva localReserva) {
}
