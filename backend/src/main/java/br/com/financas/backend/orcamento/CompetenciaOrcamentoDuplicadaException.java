package br.com.financas.backend.orcamento;

import java.time.YearMonth;

public class CompetenciaOrcamentoDuplicadaException extends RuntimeException {

    private final YearMonth competencia;

    CompetenciaOrcamentoDuplicadaException(YearMonth competencia) {
        this.competencia = competencia;
    }

    public YearMonth getCompetencia() {
        return competencia;
    }
}
