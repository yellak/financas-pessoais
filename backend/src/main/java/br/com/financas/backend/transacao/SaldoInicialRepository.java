package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface SaldoInicialRepository extends Repository<SaldoInicial, Long> {

    Optional<SaldoInicial> findById(Long usuarioId);

    @Modifying
    @Query(value = """
            INSERT INTO saldos_iniciais (usuario_id, valor)
            SELECT :usuarioId, :saldoAtual - COALESCE(SUM(valor), 0)
            FROM transacoes
            WHERE usuario_id = :usuarioId AND data <= :data
            ON CONFLICT (usuario_id) DO UPDATE SET valor = EXCLUDED.valor
            """, nativeQuery = true)
    void ajustarAoSaldoAtual(Long usuarioId, LocalDate data, BigDecimal saldoAtual);
}
