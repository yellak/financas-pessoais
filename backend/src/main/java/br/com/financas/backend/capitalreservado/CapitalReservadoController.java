package br.com.financas.backend.capitalreservado;

import java.util.List;

import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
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
@RequestMapping("/api/capital-reservado")
public class CapitalReservadoController {

    private final CapitalReservadoService service;

    public CapitalReservadoController(CapitalReservadoService service) {
        this.service = service;
    }

    @GetMapping
    public CapitalReservadoResponse consultar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.consultar(usuario.id());
    }

    @GetMapping("/propositos")
    public List<PropositoReservaResponse> listarPropositos(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.listarPropositos(usuario.id());
    }

    @GetMapping("/propositos/{id}")
    public PropositoReservaResponse buscarProposito(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id) {
        return service.buscarProposito(usuario.id(), id);
    }

    @PostMapping("/propositos")
    public ResponseEntity<PropositoReservaResponse> criarProposito(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody PropositoReservaRequest request) {
        var proposito = service.criarProposito(usuario.id(), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(proposito.id()).toUri();
        return ResponseEntity.created(location).body(proposito);
    }

    @PutMapping("/propositos/{id}")
    public PropositoReservaResponse atualizarProposito(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id,
            @Validated({Default.class, PropositoReservaRequest.Edicao.class}) @RequestBody PropositoReservaRequest request) {
        return service.atualizarProposito(usuario.id(), id, request);
    }

    @DeleteMapping("/propositos/{id}")
    public ResponseEntity<Void> excluirProposito(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id) {
        service.excluirProposito(usuario.id(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/reservas")
    public List<ReservaPendenteResponse> listarReservas(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.listarReservas(usuario.id());
    }

    @GetMapping("/reservas/{id}")
    public ReservaPendenteResponse buscarReserva(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id) {
        return service.buscarReserva(usuario.id(), id);
    }

    @PostMapping("/reservas")
    public ResponseEntity<ReservaPendenteResponse> criarReserva(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody ReservaPendenteRequest request) {
        var reserva = service.criarReserva(usuario.id(), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(reserva.id()).toUri();
        return ResponseEntity.created(location).body(reserva);
    }

    @PutMapping("/reservas/{id}")
    public ReservaPendenteResponse atualizarReserva(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id, @Valid @RequestBody ReservaPendenteRequest request) {
        return service.atualizarReserva(usuario.id(), id, request);
    }

    @DeleteMapping("/reservas/{id}")
    public ResponseEntity<Void> excluirReserva(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long id) {
        service.excluirReserva(usuario.id(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/resumo")
    public CapitalReservadoResumoResponse consultarResumo(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return service.consultarResumo(usuario.id());
    }

    @PutMapping("/valor-esperado")
    public ResponseEntity<Void> atualizarValorEsperado(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody ValorEsperadoRequest request) {
        service.atualizarValorEsperado(usuario.id(), request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reservas/aplicar")
    public ResponseEntity<Void> aplicarReservas(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        service.aplicarReservas(usuario.id());
        return ResponseEntity.noContent().build();
    }
}
