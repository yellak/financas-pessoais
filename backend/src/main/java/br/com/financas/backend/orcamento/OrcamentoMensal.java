package br.com.financas.backend.orcamento;

import java.time.LocalDate;
import java.time.YearMonth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "orcamentos_mensais")
class OrcamentoMensal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, updatable = false)
    private LocalDate competencia;

    protected OrcamentoMensal() {
    }

    OrcamentoMensal(Long usuarioId, YearMonth competencia) {
        this.usuarioId = usuarioId;
        this.competencia = competencia.atDay(1);
    }

    Long getId() {
        return id;
    }

    YearMonth getCompetencia() {
        return YearMonth.from(competencia);
    }
}
