package br.com.financas.backend.orcamento;

import java.util.List;

import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/orcamentos-mensais")
public class OrcamentoMensalController {

    private final OrcamentoMensalService service;

    public OrcamentoMensalController(OrcamentoMensalService service) {
        this.service = service;
    }

    @GetMapping
    public List<OrcamentoMensalResponse.Resumo> listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @ModelAttribute Filtro filtro) {
        return service.listar(usuario.id(), filtro.ano());
    }

    @GetMapping("/acompanhamento")
    public AcompanhamentoOrcamentoResponse acompanhar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @ModelAttribute Competencia filtro) {
        return service.acompanhar(usuario.id(), filtro.competencia());
    }

    @GetMapping("/{orcamentoId}/acompanhamento/{tipo}/{classificacaoId}/transacoes")
    public List<TransacaoAcompanhamentoResponse> listarTransacoes(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long orcamentoId,
            @PathVariable AcompanhamentoOrcamentoResponse.Tipo tipo, @PathVariable Long classificacaoId) {
        return service.listarTransacoes(usuario.id(), orcamentoId, tipo, classificacaoId);
    }

    @GetMapping("/{orcamentoId}")
    public OrcamentoMensalResponse buscar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId) {
        return service.buscar(usuario.id(), orcamentoId);
    }

    @PostMapping
    public ResponseEntity<OrcamentoMensalResponse> criar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody OrcamentoMensalRequest request) {
        var orcamento = service.criar(usuario.id(), request);
        return criado(orcamento.id(), orcamento);
    }

    @DeleteMapping("/{orcamentoId}")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId) {
        service.excluir(usuario.id(), orcamentoId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{orcamentoId}/entradas/{id}")
    public OrcamentoEntradaResponse buscarEntrada(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id) {
        return service.buscarEntrada(usuario.id(), orcamentoId, id);
    }

    @PostMapping("/{orcamentoId}/entradas")
    public ResponseEntity<OrcamentoEntradaResponse> criarEntrada(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @Valid @RequestBody OrcamentoEntradaRequest request) {
        var entrada = service.criarEntrada(usuario.id(), orcamentoId, request);
        return criado(entrada.id(), entrada);
    }

    @PutMapping("/{orcamentoId}/entradas/{id}")
    public OrcamentoEntradaResponse atualizarEntrada(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id, @Valid @RequestBody OrcamentoEntradaRequest request) {
        return service.atualizarEntrada(usuario.id(), orcamentoId, id, request);
    }

    @DeleteMapping("/{orcamentoId}/entradas/{id}")
    public ResponseEntity<Void> excluirEntrada(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id) {
        service.excluirEntrada(usuario.id(), orcamentoId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{orcamentoId}/despesas/{id}")
    public OrcamentoDespesaResponse buscarDespesa(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id) {
        return service.buscarDespesa(usuario.id(), orcamentoId, id);
    }

    @PostMapping("/{orcamentoId}/despesas")
    public ResponseEntity<OrcamentoDespesaResponse> criarDespesa(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @Valid @RequestBody OrcamentoDespesaRequest request) {
        var despesa = service.criarDespesa(usuario.id(), orcamentoId, request);
        return criado(despesa.id(), despesa);
    }

    @PostMapping("/{orcamentoId}/despesas/importar-previsoes")
    public OrcamentoMensalResponse.Importacao importarPrevisoes(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId) {
        return service.importarPrevisoes(usuario.id(), orcamentoId);
    }

    @PutMapping("/{orcamentoId}/despesas/{id}")
    public OrcamentoDespesaResponse atualizarDespesa(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id, @Valid @RequestBody OrcamentoDespesaRequest request) {
        return service.atualizarDespesa(usuario.id(), orcamentoId, id, request);
    }

    @DeleteMapping("/{orcamentoId}/despesas/{id}")
    public ResponseEntity<Void> excluirDespesa(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long orcamentoId, @PathVariable Long id) {
        service.excluirDespesa(usuario.id(), orcamentoId, id);
        return ResponseEntity.noContent().build();
    }

    private <T> ResponseEntity<T> criado(Long id, T recurso) {
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(location).body(recurso);
    }

    public record Filtro(
            @Min(value = 1, message = "{orcamento.ano.invalido}")
            @Max(value = 9999, message = "{orcamento.ano.invalido}")
            Integer ano) {
    }

    public record Competencia(
            @NotBlank(message = "{orcamento.competencia.obrigatoria}")
            @Pattern(regexp = "(?!0000)[0-9]{4}-(0[1-9]|1[0-2])", message = "{orcamento.competencia.formato}")
            String competencia) {
    }
}
