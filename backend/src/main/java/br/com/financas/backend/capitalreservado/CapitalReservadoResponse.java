package br.com.financas.backend.capitalreservado;

import java.util.List;

public record CapitalReservadoResponse(List<PropositoReservaResponse> propositos,
        List<ReservaPendenteResponse> reservasPendentes, CapitalReservadoResumoResponse resumo) {
}
