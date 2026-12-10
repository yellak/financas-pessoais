package br.com.financas.backend.capitalreservado;

import java.util.Map;

public record CapitalReservadoResumoResponse(Totais propositos, Totais reservasPendentes, String valorEsperado,
        boolean valorEsperadoAtingido) {

    public record Totais(String totalReservado, Map<LocalReserva, String> totaisPorLocal) {
    }
}
