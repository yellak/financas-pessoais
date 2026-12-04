package br.com.financas.backend.previsao;

import java.net.URI;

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
@RequestMapping("/api/previsoes-gastos")
public class PrevisaoGastoController {

    private final PrevisaoGastoService service;

    public PrevisaoGastoController(PrevisaoGastoService service) {
        this.service = service;
    }

    @GetMapping
    public PrevisoesGastosResponse listar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.listar(usuario.id());
    }

    @GetMapping("/{id}")
    public PrevisaoGastoResponse buscar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        return service.buscar(usuario.id(), id);
    }

    @PostMapping
    public ResponseEntity<PrevisaoGastoResponse> criar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody PrevisaoGastoRequest request) {
        var previsao = service.criar(usuario.id(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(previsao.id()).toUri();
        return ResponseEntity.created(location).body(previsao);
    }

    @PutMapping("/{id}")
    public PrevisaoGastoResponse atualizar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id,
            @Valid @RequestBody PrevisaoGastoRequest request) {
        return service.atualizar(usuario.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        service.excluir(usuario.id(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/zerar-valores")
    public ResponseEntity<Void> zerarValores(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        service.zerarValores(usuario.id());
        return ResponseEntity.noContent().build();
    }
}
