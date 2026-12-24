package br.com.financas.backend.orcamento;

import java.time.LocalDate;

import br.com.financas.backend.transacao.TransacaoRepository.TransacaoCategorizada;

public record TransacaoAcompanhamentoResponse(Long id, LocalDate data, String descricao, String categoriaNome,
        String valor) {

    static TransacaoAcompanhamentoResponse de(TransacaoCategorizada transacao) {
        return new TransacaoAcompanhamentoResponse(transacao.getId(), transacao.getData(), transacao.getDescricao(),
                transacao.getCategoriaNome(), transacao.getValor().toPlainString());
    }
}
