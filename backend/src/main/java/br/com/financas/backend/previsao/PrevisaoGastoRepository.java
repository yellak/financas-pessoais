package br.com.financas.backend.previsao;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PrevisaoGastoRepository extends JpaRepository<PrevisaoGasto, Long> {

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    List<PrevisaoGasto> findAllByUsuarioIdOrderByIdAsc(Long usuarioId);

    @EntityGraph(attributePaths = {"categoria", "grupoOrcamentario"})
    Optional<PrevisaoGasto> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PrevisaoGasto p where p.id = :id and p.usuarioId = :usuarioId")
    Optional<PrevisaoGasto> buscarParaAlterar(Long id, Long usuarioId);

    @Modifying
    @Query("delete from PrevisaoGasto p where p.id = :id and p.usuarioId = :usuarioId")
    int excluirPorIdEUsuario(Long id, Long usuarioId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PrevisaoGasto p set p.valorEstimado = 0 where p.usuarioId = :usuarioId and p.valorEstimado <> 0")
    int zerarValores(Long usuarioId);
}
