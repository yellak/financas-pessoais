package br.com.financas.backend.transacao;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;

record DataSaldo(LocalDate data, boolean atual, LocalDate inicioPeriodo) {

    private static final ZoneId FUSO_EXTRATO = ZoneId.of("America/Sao_Paulo");

    static LocalDate hoje() {
        return LocalDate.now(FUSO_EXTRATO);
    }

    static DataSaldo dosFiltros(List<FiltroTransacao> filtros) {
        LocalDate inicio = LocalDate.MIN;
        LocalDate fim = LocalDate.MAX;
        var diasExcluidos = new HashSet<LocalDate>();

        for (var filtro : filtros) {
            if (filtro.campo() != FiltroTransacao.Campo.DATA) {
                continue;
            }
            LocalDate data = LocalDate.parse(filtro.valor());
            boolean negar = filtro.negar();
            switch (filtro.operacao()) {
                case IGUAL -> {
                    if (negar) {
                        diasExcluidos.add(data);
                    } else {
                        inicio = posterior(inicio, data);
                        fim = anterior(fim, data);
                    }
                }
                case MAIOR -> {
                    if (negar) fim = anterior(fim, data);
                    else inicio = posterior(inicio, data.plusDays(1));
                }
                case MAIOR_OU_IGUAL -> {
                    if (negar) fim = anterior(fim, data.minusDays(1));
                    else inicio = posterior(inicio, data);
                }
                case MENOR -> {
                    if (negar) inicio = posterior(inicio, data);
                    else fim = anterior(fim, data.minusDays(1));
                }
                case MENOR_OU_IGUAL -> {
                    if (negar) inicio = posterior(inicio, data.plusDays(1));
                    else fim = anterior(fim, data);
                }
                case CONTEM -> throw new IllegalArgumentException();
            }
        }

        LocalDate hoje = hoje();
        if (fim.equals(LocalDate.MAX)) {
            return new DataSaldo(hoje, true, null);
        }
        while (diasExcluidos.contains(inicio)) {
            inicio = inicio.plusDays(1);
        }
        while (diasExcluidos.contains(fim)) {
            fim = fim.minusDays(1);
        }
        return fim.isBefore(inicio) ? null
                : new DataSaldo(fim, fim.equals(hoje), LocalDate.MIN.equals(inicio) ? null : inicio);
    }

    private static LocalDate anterior(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private static LocalDate posterior(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}
