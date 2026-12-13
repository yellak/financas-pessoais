package br.com.financas.backend.usuario;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ConviteCadastroRepository extends JpaRepository<ConviteCadastro, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO convites_cadastro (email, codigo_hash, emitido_em, expira_em)
            VALUES (:email, :hash, :emissao, :expiracao)
            ON CONFLICT (LOWER(email)) DO UPDATE SET
                email = EXCLUDED.email, codigo_hash = EXCLUDED.codigo_hash,
                emitido_em = EXCLUDED.emitido_em, expira_em = EXCLUDED.expira_em,
                usado_em = NULL, revogado_em = NULL
            """, nativeQuery = true)
    void emitir(String email, byte[] hash, Instant emissao, Instant expiracao);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ConviteCadastro c where lower(c.email) = lower(:email)")
    Optional<ConviteCadastro> buscarParaAlterar(String email);

    @Query("select c from ConviteCadastro c order by lower(c.email)")
    List<ConviteCadastro> listarPorEmail();
}
