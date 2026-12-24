package br.com.financas.backend.orcamento;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface OrcamentoDespesaRepository extends JpaRepository<OrcamentoDespesa, Long> {

    List<OrcamentoDespesa> findAllByUsuarioIdAndOrcamentoIdIn(Long usuarioId, Collection<Long> orcamentoIds);

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    List<OrcamentoDespesa> findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(Long usuarioId, Long orcamentoId);

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    Optional<OrcamentoDespesa> findByUsuarioIdAndOrcamentoIdAndId(Long usuarioId, Long orcamentoId, Long id);

    boolean existsByUsuarioIdAndOrcamentoIdAndCategoria_Id(Long usuarioId, Long orcamentoId, Long categoriaId);

    boolean existsByUsuarioIdAndOrcamentoIdAndGrupoOrcamentario_Id(Long usuarioId, Long orcamentoId, Long grupoId);

    @Modifying
    @Query(value = """
            INSERT INTO orcamento_despesas
                (usuario_id, orcamento_id, categoria_id, grupo_orcamentario_id, tipo, valor_informado)
            SELECT previsao.usuario_id, :orcamentoId, previsao.categoria_id, previsao.grupo_orcamentario_id,
                'FIXO', SUM(previsao.valor_estimado)
            FROM previsoes_gastos previsao
            WHERE previsao.usuario_id = :usuarioId
            GROUP BY previsao.usuario_id, previsao.categoria_id, previsao.grupo_orcamentario_id
            ORDER BY MIN(previsao.id)
            """, nativeQuery = true)
    int importarPrevisoes(Long usuarioId, Long orcamentoId);
}
