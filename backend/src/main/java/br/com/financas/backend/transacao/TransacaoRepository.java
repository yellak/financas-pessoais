package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TransacaoRepository extends JpaRepository<Transacao, Long>, JpaSpecificationExecutor<Transacao>,
        TransacaoRepositorySomas {

    Optional<Transacao> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Query("select sum(t.valor) from Transacao t where t.usuarioId = :usuarioId and t.data <= :data")
    Optional<BigDecimal> somarAteData(Long usuarioId, LocalDate data);

    @Query("""
            select c.id as categoriaId, c.nome as categoriaNome,
                   sum(case when t.valor > 0 then t.valor else 0 end) as entradas,
                   sum(case when t.valor < 0 then -t.valor else 0 end) as saidas,
                   sum(-t.valor) as gastoLiquido
            from Transacao t join t.categoria c
            where t.usuarioId = :usuarioId and t.data >= :inicio and t.data < :fim
            group by c.id, c.nome
            order by gastoLiquido desc, c.id asc
            """)
    List<TotaisPorCategoria> somarPorCategoriaNoPeriodo(Long usuarioId, LocalDate inicio, LocalDate fim);

    @Query("""
            select t.id as id, t.data as data, t.descricao as descricao, c.nome as categoriaNome, t.valor as valor
            from Transacao t join t.categoria c
            where t.usuarioId = :usuarioId and t.data >= :inicio and t.data < :fim and c.id in :categorias
            order by t.data desc, t.id desc
            """)
    List<TransacaoCategorizada> listarPorCategoriasNoPeriodo(Long usuarioId, LocalDate inicio, LocalDate fim,
            Collection<Long> categorias);

    interface TransacaoCategorizada {
        Long getId();

        LocalDate getData();

        String getDescricao();

        String getCategoriaNome();

        BigDecimal getValor();
    }

    interface TotaisPorCategoria {
        Long getCategoriaId();

        String getCategoriaNome();

        BigDecimal getEntradas();

        BigDecimal getSaidas();

        BigDecimal getGastoLiquido();
    }

    @Query(value = """
            SELECT codigo_transacao FROM transacoes
            WHERE usuario_id = :usuarioId AND conta_origem_id = :contaOrigemId
              AND codigo_transacao IN (:codigos)
            """, nativeQuery = true)
    Set<String> buscarCodigosImportados(Long usuarioId, String contaOrigemId, Collection<String> codigos);

    @Modifying
    @Query(value = """
            INSERT INTO transacoes (usuario_id, categoria_id, data, descricao, valor, conta_origem_id, codigo_transacao)
            VALUES (:usuarioId, :categoriaId, :data, :descricao, :valor, :contaOrigemId, :codigoTransacao)
            ON CONFLICT (usuario_id, conta_origem_id, codigo_transacao)
                WHERE conta_origem_id IS NOT NULL AND codigo_transacao IS NOT NULL
            DO NOTHING
            """, nativeQuery = true)
    int inserirImportada(Long usuarioId, Long categoriaId, LocalDate data, String descricao, BigDecimal valor,
            String contaOrigemId, String codigoTransacao);

    @Modifying
    @Query("delete from Transacao t where t.id = :id and t.usuarioId = :usuarioId")
    int excluirPorIdEUsuario(Long id, Long usuarioId);
}
