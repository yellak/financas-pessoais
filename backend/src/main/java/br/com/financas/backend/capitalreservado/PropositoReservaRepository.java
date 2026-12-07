package br.com.financas.backend.capitalreservado;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PropositoReservaRepository extends JpaRepository<PropositoReserva, Long> {

    List<PropositoReserva> findAllByUsuarioIdOrderByIdAsc(Long usuarioId);

    Optional<PropositoReserva> findByIdAndUsuarioId(Long id, Long usuarioId);

    boolean existsByIdAndUsuarioId(Long id, Long usuarioId);

    @Query("""
            select p.localReserva as local, sum(p.valorReservado) as valor
            from PropositoReserva p where p.usuarioId = :usuarioId
            group by p.localReserva
            """)
    List<TotalPorLocal> somarPorLocal(Long usuarioId);

    @Modifying
    @Query(value = """
            UPDATE propositos_reserva p
            SET valor_reservado = p.valor_reservado + somas.valor
            FROM (
                SELECT proposito_id, SUM(valor_reservado) AS valor
                FROM reservas_pendentes
                WHERE usuario_id = :usuarioId
                GROUP BY proposito_id
            ) somas
            WHERE p.usuario_id = :usuarioId AND p.id = somas.proposito_id
            """, nativeQuery = true)
    int aplicarReservas(Long usuarioId);
}
