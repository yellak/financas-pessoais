package br.com.financas.backend.orcamento;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface OrcamentoMensalRepository extends JpaRepository<OrcamentoMensal, Long> {

    List<OrcamentoMensal> findAllByUsuarioIdOrderByCompetenciaDesc(Long usuarioId);

    List<OrcamentoMensal> findAllByUsuarioIdAndCompetenciaBetweenOrderByCompetenciaDesc(
            Long usuarioId, LocalDate inicio, LocalDate fim);

    Optional<OrcamentoMensal> findByIdAndUsuarioId(Long id, Long usuarioId);

    Optional<OrcamentoMensal> findByUsuarioIdAndCompetencia(Long usuarioId, LocalDate competencia);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrcamentoMensal o where o.id = :id and o.usuarioId = :usuarioId")
    Optional<OrcamentoMensal> buscarParaAlterar(Long id, Long usuarioId);
}
