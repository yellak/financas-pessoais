package br.com.financas.backend.transacao;

import java.time.LocalDate;
import java.util.List;

public record ResumoMensalTransacoesResponse(String competencia, SaldoAtual saldoAtual, String entradas,
        String saidas, String resultado, List<GastoCategoria> gastosPorCategoria) {

    public record SaldoAtual(LocalDate data, String valor) {
    }

    public record GastoCategoria(Long id, String nome, String valor) {
    }
}
