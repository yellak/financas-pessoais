package br.com.financas.backend.capitalreservado;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReservaPendenteRepository extends JpaRepository<ReservaPendente, Long> {

    List<ReservaPendente> findAllByUsuarioIdOrderByIdAsc(Long usuarioId);

    Optional<ReservaPendente> findByIdAndUsuarioId(Long id, Long usuarioId);

    boolean existsByUsuarioIdAndPropositoId(Long usuarioId, Long propositoId);

    @Query("""
            select p.localReserva as local, sum(r.valorReservado) as valor
            from ReservaPendente r
            join PropositoReserva p on p.id = r.propositoId and p.usuarioId = r.usuarioId
            where r.usuarioId = :usuarioId
            group by p.localReserva
            """)
    List<TotalPorLocal> somarPorLocal(Long usuarioId);

    @Modifying
    @Query("delete from ReservaPendente r where r.usuarioId = :usuarioId")
    int excluirTodasDoUsuario(Long usuarioId);
}
