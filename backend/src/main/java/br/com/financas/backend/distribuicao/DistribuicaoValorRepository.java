package br.com.financas.backend.distribuicao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface DistribuicaoValorRepository extends JpaRepository<DistribuicaoValor, Long> {

    @Modifying
    @Query("""
            update DistribuicaoValor d set d.valorDistribuir = 0, d.considerarDizimo = false
            where d.usuarioId = :usuarioId and (d.valorDistribuir <> 0 or d.considerarDizimo = true)
            """)
    int zerarConfiguracao(Long usuarioId);
}
