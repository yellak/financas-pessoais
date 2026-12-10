package br.com.financas.backend.orcamento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OrcamentoMensalRequest(
        @NotBlank(message = "{orcamento.competencia.obrigatoria}")
        @Pattern(regexp = "(?!0000)[0-9]{4}-(0[1-9]|1[0-2])", message = "{orcamento.competencia.formato}")
        String competencia,
        Boolean importarGastosPrevistos) {
}
