package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;

interface TotalPorLocal {

    LocalReserva getLocal();

    BigDecimal getValor();
}
