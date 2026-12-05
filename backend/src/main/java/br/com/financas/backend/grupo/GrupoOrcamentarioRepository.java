package br.com.financas.backend.grupo;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface GrupoOrcamentarioRepository extends JpaRepository<GrupoOrcamentario, Long> {

    @EntityGraph(attributePaths = "categorias")
    List<GrupoOrcamentario> findAllByUsuarioIdOrderByNomeAscIdAsc(Long usuarioId);

    @EntityGraph(attributePaths = "categorias")
    Optional<GrupoOrcamentario> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Query("select g from GrupoOrcamentario g where g.id = :id and g.usuarioId = :usuarioId")
    Optional<GrupoOrcamentario> buscarReferencia(Long id, Long usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GrupoOrcamentario g where g.id = :id and g.usuarioId = :usuarioId")
    Optional<GrupoOrcamentario> buscarParaAlterar(Long id, Long usuarioId);
}
