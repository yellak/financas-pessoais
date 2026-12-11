package br.com.financas.backend.transacao;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
import br.com.financas.backend.transacao.ArquivoOfx.Identificacao;
import br.com.financas.backend.transacao.ArquivoOfx.Lancamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ImportacaoOfxService {

    private static final Logger log = LoggerFactory.getLogger(ImportacaoOfxService.class);
    // Lotes concorrentes adquirem as chaves únicas na mesma ordem.
    private static final Comparator<String> ORDEM_CHAVE = Comparator.nullsLast(Comparator.naturalOrder());
    private static final Comparator<Identificacao> ORDEM_IDENTIFICACAO =
            Comparator.comparing(Identificacao::conta, ORDEM_CHAVE).thenComparing(Identificacao::codigo, ORDEM_CHAVE);

    private final ArquivoOfx arquivo;
    private final TransacaoRepository transacoes;
    private final CategoriaRepository categorias;

    ImportacaoOfxService(ArquivoOfx arquivo, TransacaoRepository transacoes, CategoriaRepository categorias) {
        this.arquivo = arquivo;
        this.transacoes = transacoes;
        this.categorias = categorias;
    }

    @Transactional(readOnly = true)
    List<Lancamento> preparar(Long usuarioId, byte[] conteudo) {
        List<Lancamento> lancamentos = arquivo.ler(conteudo);
        var codigosPorConta = lancamentos.stream().map(Lancamento::identificacao).filter(Identificacao::completa)
                .collect(Collectors.groupingBy(Identificacao::conta,
                        Collectors.mapping(Identificacao::codigo, Collectors.toSet())));

        Set<Identificacao> conhecidos = new HashSet<>();
        codigosPorConta.forEach((conta, codigos) -> transacoes.buscarCodigosImportados(usuarioId, conta, codigos)
                .forEach(codigo -> conhecidos.add(new Identificacao(conta, codigo))));

        return lancamentos.stream().filter(lancamento -> !lancamento.identificacao().completa()
                || conhecidos.add(lancamento.identificacao())).toList();
    }

    @Transactional
    public Resultado inserir(Long usuarioId, List<TransacaoRequest> ajustes, List<Lancamento> originais) {
        Set<Long> ids = ajustes.stream().map(TransacaoRequest::categoriaId).collect(Collectors.toSet());
        Set<Long> disponiveis = categorias.findAllByUsuarioIdAndIdIn(usuarioId, ids).stream().map(Categoria::getId)
                .collect(Collectors.toSet());
        ajustes.stream().map(TransacaoRequest::categoriaId).filter(id -> !disponiveis.contains(id)).findFirst()
                .ifPresent(id -> { throw new CategoriaNaoEncontradaException(id); });

        int inseridas = 0;
        var indices = IntStream.range(0, ajustes.size()).boxed()
                .sorted(Comparator.comparing(indice -> originais.get(indice).identificacao(), ORDEM_IDENTIFICACAO))
                .toList();
        for (int indice : indices) {
            TransacaoRequest ajuste = ajustes.get(indice);
            Identificacao identificacao = originais.get(indice).identificacao();
            inseridas += transacoes.inserirImportada(usuarioId, ajuste.categoriaId(), ajuste.data(), ajuste.descricao(),
                    ajuste.valor(), identificacao.conta(), identificacao.codigo());
        }
        var resultado = new Resultado(inseridas, ajustes.size() - inseridas);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue("quantidadeInserida", resultado.inseridas())
                        .addKeyValue("quantidadeIgnorada", resultado.ignoradas()).log("Importação OFX finalizada");
            }
        });
        return resultado;
    }

    public record Resultado(int inseridas, int ignoradas) {
    }
}
