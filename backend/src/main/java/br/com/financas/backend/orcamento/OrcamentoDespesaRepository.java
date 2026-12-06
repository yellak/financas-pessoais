package br.com.financas.backend.orcamento;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrcamentoDespesaRepository extends JpaRepository<OrcamentoDespesa, Long> {

    List<OrcamentoDespesa> findAllByUsuarioIdAndOrcamentoIdIn(Long usuarioId, Collection<Long> orcamentoIds);

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    List<OrcamentoDespesa> findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(Long usuarioId, Long orcamentoId);

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    Optional<OrcamentoDespesa> findByUsuarioIdAndOrcamentoIdAndId(Long usuarioId, Long orcamentoId, Long id);
}
