package br.com.financas.backend.transacao;

import java.math.BigDecimal;

import org.springframework.data.jpa.domain.Specification;

interface TransacaoRepositorySomas {

    BigDecimal somarFiltradas(Specification<Transacao> filtro);
}
