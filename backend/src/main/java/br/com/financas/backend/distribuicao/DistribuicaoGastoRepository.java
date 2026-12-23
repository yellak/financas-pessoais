package br.com.financas.backend.distribuicao;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface DistribuicaoGastoRepository extends JpaRepository<DistribuicaoGasto, Long> {

    List<DistribuicaoGasto> findAllByUsuarioIdOrderByIdAsc(Long usuarioId);

    Optional<DistribuicaoGasto> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Modifying
    @Query("delete from DistribuicaoGasto g where g.id = :id and g.usuarioId = :usuarioId")
    int excluirPorIdEUsuario(Long id, Long usuarioId);

    @Modifying
    @Query("update DistribuicaoGasto g set g.valor = 0 where g.usuarioId = :usuarioId and g.valor <> 0")
    int zerarValores(Long usuarioId);
}
