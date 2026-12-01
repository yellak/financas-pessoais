package br.com.financas.backend.transacao;

import java.math.BigDecimal;

import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transacoes/saldo-atual")
public class SaldoController {

    private final SaldoService service;

    public SaldoController(SaldoService service) {
        this.service = service;
    }

    @GetMapping
    public SaldoAtualResponse buscar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return SaldoAtualResponse.de(service.buscarAtual(usuario.id()));
    }

    @PutMapping
    public SaldoAtualResponse atualizar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody SaldoAtualRequest request) {
        service.atualizarAtual(usuario.id(), request.valor());
        return SaldoAtualResponse.de(request.valor());
    }

    public record SaldoAtualRequest(
            @NotNull(message = "{transacao.saldoAtual.valor.obrigatorio}")
            @Digits(integer = 37, fraction = 2, message = "{transacao.valor.formato}") BigDecimal valor) {
    }

    public record SaldoAtualResponse(String valor) {

        static SaldoAtualResponse de(BigDecimal valor) {
            return new SaldoAtualResponse(valor.setScale(2).toPlainString());
        }
    }
}
