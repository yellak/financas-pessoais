package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface CapitalReservadoConfiguracaoRepository extends Repository<CapitalReservadoConfiguracao, Long> {

    @Query("select c.valorEsperado from CapitalReservadoConfiguracao c where c.usuarioId = :usuarioId")
    Optional<BigDecimal> buscarValorEsperado(Long usuarioId);

    @Modifying
    @Query(value = """
            INSERT INTO capital_reservado_configuracoes (usuario_id, valor_esperado)
            VALUES (:usuarioId, :valorEsperado)
            ON CONFLICT (usuario_id) DO UPDATE SET valor_esperado = EXCLUDED.valor_esperado
            """, nativeQuery = true)
    void salvarValorEsperado(Long usuarioId, BigDecimal valorEsperado);
}
