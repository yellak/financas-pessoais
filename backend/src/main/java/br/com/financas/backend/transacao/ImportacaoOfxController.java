package br.com.financas.backend.transacao;

import java.io.IOException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import br.com.financas.backend.transacao.ArquivoOfx.Lancamento;
import br.com.financas.backend.transacao.ImportacaoOfxException.Motivo;
import br.com.financas.backend.usuario.UsuarioAutenticado;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/transacoes/importacao")
public class ImportacaoOfxController {

    private static final String ATRIBUTO = ImportacaoOfxController.class.getName() + ".lote";

    private final ImportacaoOfxService service;

    public ImportacaoOfxController(ImportacaoOfxService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Revisao preparar(@AuthenticationPrincipal UsuarioAutenticado usuario, HttpSession sessao,
            @RequestParam("arquivo") MultipartFile arquivo) {
        List<Lancamento> lancamentos;
        try {
            lancamentos = service.preparar(usuario.id(), arquivo.getBytes());
        } catch (IOException e) {
            throw new ImportacaoOfxException(Motivo.ARQUIVO_INVALIDO);
        }
        if (lancamentos.isEmpty()) {
            return new Revisao(null, List.of());
        }

        var lote = new Lote(usuario.id(), lancamentos);
        sessao.setAttribute(ATRIBUTO, lote);
        return new Revisao(lote.id, lancamentos.stream().map(TransacaoPendente::de).toList());
    }

    @PostMapping("/{id}/finalizar")
    public ImportacaoOfxService.Resultado finalizar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            HttpSession sessao, @PathVariable UUID id, @Valid @RequestBody Finalizacao request) {
        Lote lote = buscar(sessao, usuario.id(), id);
        synchronized (lote) {
            if (lote.resultado != null) return lote.resultado;
            if (lote.lancamentos.isEmpty()) throw new ImportacaoOfxException(Motivo.REVISAO_INDISPONIVEL);
            var lancamentosMantidos = request.selecionarLancamentos(lote.lancamentos);
            lote.resultado = service.inserir(usuario.id(), request.transacoes(), lancamentosMantidos);
            lote.lancamentos = List.of();
            return lote.resultado;
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> descartar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            HttpSession sessao, @PathVariable UUID id) {
        Lote lote = buscar(sessao, usuario.id(), id);
        synchronized (lote) {
            lote.lancamentos = List.of();
        }
        return ResponseEntity.noContent().build();
    }

    private Lote buscar(HttpSession sessao, Long usuarioId, UUID id) {
        if (sessao.getAttribute(ATRIBUTO) instanceof Lote lote && lote.id.equals(id)
                && lote.usuarioId.equals(usuarioId)) return lote;
        throw new ImportacaoOfxException(Motivo.REVISAO_INDISPONIVEL);
    }

    public record Finalizacao(
            @NotNull(message = "{transacao.importacao.loteObrigatorio}")
            @Size(min = 1, max = ArquivoOfx.MAX_LANCAMENTOS, message = "{transacao.importacao.loteTamanho}")
            List<@NotNull(message = "{transacao.importacao.loteObrigatorio}") @Valid TransacaoRequest> transacoes,
            @Size(max = ArquivoOfx.MAX_LANCAMENTOS, message = "{transacao.importacao.remocoesInvalidas.detalhe}")
            List<@NotNull(message = "{transacao.importacao.remocoesInvalidas.detalhe}")
                    @PositiveOrZero(message = "{transacao.importacao.remocoesInvalidas.detalhe}")
                    Integer> indicesRemovidos) {

        public Finalizacao {
            if (indicesRemovidos == null) indicesRemovidos = List.of();
        }

        private List<Lancamento> selecionarLancamentos(List<Lancamento> originais) {
            var removidos = new HashSet<>(indicesRemovidos);
            if (removidos.size() != indicesRemovidos.size() || removidos.stream().anyMatch(i -> i >= originais.size())) {
                throw new ImportacaoOfxException(Motivo.REMOCOES_INVALIDAS);
            }
            if (originais.size() - removidos.size() != transacoes.size()) {
                throw new ImportacaoOfxException(Motivo.LOTE_INCOMPLETO);
            }
            return IntStream.range(0, originais.size()).filter(i -> !removidos.contains(i))
                    .mapToObj(originais::get).toList();
        }
    }

    public record Revisao(UUID id, List<TransacaoPendente> transacoes) {
    }

    public record TransacaoPendente(LocalDate data, String descricao, String valor) {
        private static TransacaoPendente de(Lancamento lancamento) {
            String valor = lancamento.valor() == null ? null : lancamento.valor().toPlainString();
            return new TransacaoPendente(lancamento.data(), lancamento.descricao(), valor);
        }
    }

    private static class Lote {
        private final UUID id = UUID.randomUUID();
        private final Long usuarioId;
        private List<Lancamento> lancamentos;
        private ImportacaoOfxService.Resultado resultado;

        private Lote(Long usuarioId, List<Lancamento> lancamentos) {
            this.usuarioId = usuarioId;
            this.lancamentos = lancamentos;
        }
    }
}
