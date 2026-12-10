package br.com.financas.backend.distribuicao;

import java.util.List;

public record DistribuicaoValorResponse(String valorDistribuir, boolean considerarDizimo, String dizimo,
        String totalGastos, String restante, List<DistribuicaoGastoResponse> gastos) {
}
