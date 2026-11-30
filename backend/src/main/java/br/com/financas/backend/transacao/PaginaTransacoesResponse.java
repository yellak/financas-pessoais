package br.com.financas.backend.transacao;

import java.util.List;

import org.springframework.data.domain.Page;

public record PaginaTransacoesResponse(List<TransacaoResponse> itens, int pagina, int tamanho,
        long totalElementos, int totalPaginas) {

    static PaginaTransacoesResponse de(Page<Transacao> resultado) {
        return new PaginaTransacoesResponse(resultado.map(TransacaoResponse::de).getContent(), resultado.getNumber(),
                resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages());
    }
}
