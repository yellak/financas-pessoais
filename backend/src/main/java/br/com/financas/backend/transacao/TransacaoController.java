package br.com.financas.backend.transacao;

import java.net.URI;

import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/transacoes")
public class TransacaoController {

    private final TransacaoService service;

    public TransacaoController(TransacaoService service) {
        this.service = service;
    }

    @GetMapping
    public PaginaTransacoesResponse listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @ModelAttribute ConsultaTransacoes consulta) {
        return service.listar(usuario.id(), consulta);
    }

    @GetMapping("/resumo-mensal")
    public ResumoMensalTransacoesResponse resumoMensal(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @ModelAttribute ConsultaResumoMensal consulta) {
        return service.resumirMes(usuario.id(), consulta.competencia());
    }

    public record ConsultaResumoMensal(
            @Pattern(regexp = "(?!0000)[0-9]{4}-(0[1-9]|1[0-2])", message = "{transacao.resumo.competencia.formato}")
            String competencia) {
    }

    @PostMapping("/busca")
    public PaginaTransacoesResponse buscar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody ConsultaTransacoes consulta) {
        return service.listar(usuario.id(), consulta);
    }

    @GetMapping("/{id}")
    public TransacaoResponse buscar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        return service.buscar(usuario.id(), id);
    }

    @PostMapping
    public ResponseEntity<TransacaoResponse> criar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody TransacaoRequest request) {
        TransacaoResponse transacao = service.criar(usuario.id(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(transacao.id()).toUri();
        return ResponseEntity.created(location).body(transacao);
    }

    @PutMapping("/{id}")
    public TransacaoResponse atualizar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id,
            @Valid @RequestBody TransacaoRequest request) {
        return service.atualizar(usuario.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        service.excluir(usuario.id(), id);
        return ResponseEntity.noContent().build();
    }
}
