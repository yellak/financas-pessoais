package br.com.financas.backend.transacao;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TransacaoRepository extends JpaRepository<Transacao, Long>, JpaSpecificationExecutor<Transacao> {

    Optional<Transacao> findByIdAndUsuarioId(Long id, Long usuarioId);

    @Modifying
    @Query("delete from Transacao t where t.id = :id and t.usuarioId = :usuarioId")
    int excluirPorIdEUsuario(Long id, Long usuarioId);
}
