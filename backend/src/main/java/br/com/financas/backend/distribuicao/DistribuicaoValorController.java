package br.com.financas.backend.distribuicao;

import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/distribuicao-valor")
public class DistribuicaoValorController {

    private final DistribuicaoValorService service;

    public DistribuicaoValorController(DistribuicaoValorService service) {
        this.service = service;
    }

    @GetMapping
    public DistribuicaoValorResponse consultar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.consultar(usuario.id());
    }

    @PutMapping
    public DistribuicaoValorResponse atualizar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody DistribuicaoValorRequest request) {
        return service.atualizar(usuario.id(), request);
    }

    @GetMapping("/gastos/{id}")
    public DistribuicaoGastoResponse buscarGasto(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id) {
        return service.buscarGasto(usuario.id(), id);
    }

    @PostMapping("/gastos")
    public ResponseEntity<DistribuicaoGastoResponse> criarGasto(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody DistribuicaoGastoRequest request) {
        var gasto = service.criarGasto(usuario.id(), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(gasto.id()).toUri();
        return ResponseEntity.created(location).body(gasto);
    }

    @PutMapping("/gastos/{id}")
    public DistribuicaoGastoResponse atualizarGasto(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id, @Valid @RequestBody DistribuicaoGastoRequest request) {
        return service.atualizarGasto(usuario.id(), id, request);
    }

    @DeleteMapping("/gastos/{id}")
    public ResponseEntity<Void> excluirGasto(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        service.excluirGasto(usuario.id(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/zerar-tudo")
    public ResponseEntity<Void> zerarTudo(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        service.zerarTudo(usuario.id());
        return ResponseEntity.noContent().build();
    }
}
