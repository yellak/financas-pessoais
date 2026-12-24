package br.com.financas.backend.transacao;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;

public record PaginaTransacoesResponse(List<TransacaoResponse> itens, int pagina, int tamanho,
        long totalElementos, int totalPaginas, Saldo saldo, VariacaoSaldo variacaoSaldo) {

    static PaginaTransacoesResponse de(Page<Transacao> resultado, Saldo saldo, VariacaoSaldo variacaoSaldo) {
        return new PaginaTransacoesResponse(resultado.map(TransacaoResponse::de).getContent(), resultado.getNumber(),
                resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages(), saldo, variacaoSaldo);
    }

    public record Saldo(LocalDate data, String valor, boolean atual) {
    }

    public record VariacaoSaldo(LocalDate inicio, LocalDate fim, String valor) {
    }
}
