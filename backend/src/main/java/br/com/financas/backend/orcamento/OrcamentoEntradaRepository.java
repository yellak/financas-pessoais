package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface OrcamentoEntradaRepository extends JpaRepository<OrcamentoEntrada, Long> {

    List<OrcamentoEntrada> findAllByUsuarioIdAndOrcamentoIdIn(Long usuarioId, Collection<Long> orcamentoIds);

    @EntityGraph(attributePaths = "categoria")
    List<OrcamentoEntrada> findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(Long usuarioId, Long orcamentoId);

    @EntityGraph(attributePaths = "categoria")
    Optional<OrcamentoEntrada> findByUsuarioIdAndOrcamentoIdAndId(Long usuarioId, Long orcamentoId, Long id);

    @Query("""
            select coalesce(sum(e.valor), 0) from OrcamentoEntrada e
            where e.usuarioId = :usuarioId and e.orcamentoId = :orcamentoId
            """)
    BigDecimal somar(Long usuarioId, Long orcamentoId);
}
