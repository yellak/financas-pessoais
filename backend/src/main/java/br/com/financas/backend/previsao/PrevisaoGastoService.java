package br.com.financas.backend.previsao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional(readOnly = true)
public class PrevisaoGastoService {

    private static final Logger log = LoggerFactory.getLogger(PrevisaoGastoService.class);

    private final PrevisaoGastoRepository repository;
    private final CategoriaRepository categorias;

    public PrevisaoGastoService(PrevisaoGastoRepository repository, CategoriaRepository categorias) {
        this.repository = repository;
        this.categorias = categorias;
    }

    public PrevisoesGastosResponse listar(Long usuarioId) {
        var previsoes = repository.findAllByUsuarioIdOrderByIdAsc(usuarioId);
        List<PrevisaoGastoResponse> itens = new ArrayList<>(previsoes.size());
        Map<Long, TotalCategoria> totais = new HashMap<>();
        BigDecimal totalEstimado = BigDecimal.ZERO.setScale(2);

        for (var previsao : previsoes) {
            var item = PrevisaoGastoResponse.de(previsao);
            itens.add(item);
            BigDecimal valor = previsao.getValorEstimado();
            totalEstimado = totalEstimado.add(valor);
            totais.compute(item.categoriaId(), (id, total) ->
                    new TotalCategoria(id, item.categoriaNome(), total == null ? valor : total.valor().add(valor)));
        }

        var totaisPorCategoria = totais.values().stream()
                .sorted(Comparator.comparing(TotalCategoria::valor).reversed().thenComparing(TotalCategoria::id))
                .map(total -> new PrevisoesGastosResponse.TotalPorCategoria(total.id(), total.nome(),
                        total.valor().toPlainString()))
                .toList();
        return new PrevisoesGastosResponse(itens, totalEstimado.toPlainString(), totaisPorCategoria);
    }

    public PrevisaoGastoResponse buscar(Long usuarioId, Long id) {
        return repository.findByIdAndUsuarioId(id, usuarioId).map(PrevisaoGastoResponse::de)
                .orElseThrow(() -> new PrevisaoGastoNaoEncontradaException(id));
    }

    @Transactional
    public PrevisaoGastoResponse criar(Long usuarioId, PrevisaoGastoRequest request) {
        var categoria = buscarCategoria(usuarioId, request.categoriaId());
        return salvar(new PrevisaoGasto(usuarioId, categoria, request), "Previsão de gasto criada");
    }

    @Transactional
    public PrevisaoGastoResponse atualizar(Long usuarioId, Long id, PrevisaoGastoRequest request) {
        var previsao = repository.buscarParaAlterar(id, usuarioId)
                .orElseThrow(() -> new PrevisaoGastoNaoEncontradaException(id));
        var categoria = buscarCategoria(usuarioId, request.categoriaId());
        previsao.atualizar(categoria, request);
        return salvar(previsao, "Previsão de gasto atualizada");
    }

    @Transactional
    public void excluir(Long usuarioId, Long id) {
        if (repository.excluirPorIdEUsuario(id, usuarioId) == 0) {
            throw new PrevisaoGastoNaoEncontradaException(id);
        }
        registrarAposCommit("Previsão de gasto excluída", "previsaoId", id);
    }

    @Transactional
    public void zerarValores(Long usuarioId) {
        int alteradas = repository.zerarValores(usuarioId);
        if (alteradas > 0) {
            registrarAposCommit("Valores das previsões de gastos zerados", "previsoesAlteradas", alteradas);
        }
    }

    private Categoria buscarCategoria(Long usuarioId, Long categoriaId) {
        return categorias.findByIdAndUsuarioId(categoriaId, usuarioId)
                .orElseThrow(() -> new CategoriaNaoEncontradaException(categoriaId));
    }

    private PrevisaoGastoResponse salvar(PrevisaoGasto previsao, String evento) {
        PrevisaoGasto salva;
        try {
            salva = repository.saveAndFlush(previsao);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao) {
                if ("fk_previsoes_gastos_categoria_usuario".equals(violacao.getConstraintName())) {
                    throw new CategoriaNaoEncontradaException(previsao.getCategoria().getId());
                }
                if ("fk_previsoes_gastos_usuario".equals(violacao.getConstraintName())) {
                    throw new CredentialsExpiredException(null);
                }
            }
            throw exception;
        }
        registrarAposCommit(evento, "previsaoId", salva.getId());
        return PrevisaoGastoResponse.de(salva);
    }

    private void registrarAposCommit(String evento, String chave, Number valor) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue(chave, valor).log(evento);
            }
        });
    }

    private record TotalCategoria(Long id, String nome, BigDecimal valor) {
    }
}
