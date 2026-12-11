package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TransacaoRepository extends JpaRepository<Transacao, Long>, JpaSpecificationExecutor<Transacao> {

    Optional<Transacao> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Query("select sum(t.valor) from Transacao t where t.usuarioId = :usuarioId and t.data <= :data")
    Optional<BigDecimal> somarAteData(Long usuarioId, LocalDate data);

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
