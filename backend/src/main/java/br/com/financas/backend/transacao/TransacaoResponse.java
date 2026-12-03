package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransacaoResponse(Long id, Long usuarioId, LocalDate data, Long categoriaId, String descricao,
        BigDecimal valor) {

    static TransacaoResponse de(Transacao transacao) {
        return new TransacaoResponse(transacao.getId(), transacao.getUsuarioId(), transacao.getData(),
                transacao.getCategoriaId(), transacao.getDescricao(), transacao.getValor());
    }
}
