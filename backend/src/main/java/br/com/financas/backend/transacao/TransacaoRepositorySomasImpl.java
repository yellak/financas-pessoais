package br.com.financas.backend.transacao;

import java.math.BigDecimal;

import jakarta.persistence.EntityManager;
import org.springframework.data.jpa.domain.Specification;

class TransacaoRepositorySomasImpl implements TransacaoRepositorySomas {

    private final EntityManager entityManager;

    TransacaoRepositorySomasImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public BigDecimal somarFiltradas(Specification<Transacao> filtro) {
        var criterios = entityManager.getCriteriaBuilder();
        var consulta = criterios.createQuery(BigDecimal.class);
        var transacao = consulta.from(Transacao.class);
        var soma = criterios.sum(transacao.<BigDecimal>get("valor"));
        consulta.select(criterios.coalesce(soma, BigDecimal.ZERO))
                .where(filtro.toPredicate(transacao, consulta, criterios));
        return entityManager.createQuery(consulta).getSingleResult();
    }
}
