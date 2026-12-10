package br.com.financas.backend.distribuicao;

public record DistribuicaoGastoResponse(Long id, String nome, String valor) {

    static DistribuicaoGastoResponse de(DistribuicaoGasto gasto) {
        return new DistribuicaoGastoResponse(gasto.getId(), gasto.getNome(), gasto.getValor().toPlainString());
    }
}
