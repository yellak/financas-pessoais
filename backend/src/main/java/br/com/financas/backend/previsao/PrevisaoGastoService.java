package br.com.financas.backend.previsao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
import br.com.financas.backend.grupo.GrupoOrcamentario;
import br.com.financas.backend.grupo.GrupoOrcamentarioNaoEncontradoException;
import br.com.financas.backend.grupo.GrupoOrcamentarioRepository;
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
    private final GrupoOrcamentarioRepository grupos;

    public PrevisaoGastoService(PrevisaoGastoRepository repository, CategoriaRepository categorias,
            GrupoOrcamentarioRepository grupos) {
        this.repository = repository;
        this.categorias = categorias;
        this.grupos = grupos;
    }

    public PrevisoesGastosResponse listar(Long usuarioId) {
        var previsoes = repository.findAllByUsuarioIdOrderByIdAsc(usuarioId);
        List<PrevisaoGastoResponse> itens = new ArrayList<>(previsoes.size());
        Map<Long, TotalClassificacao> categoriasSomadas = new HashMap<>();
        Map<Long, TotalClassificacao> gruposSomados = new HashMap<>();
        BigDecimal totalEstimado = BigDecimal.ZERO.setScale(2);

        for (var previsao : previsoes) {
            var item = PrevisaoGastoResponse.de(previsao);
            itens.add(item);
            BigDecimal valor = previsao.getValorEstimado();
            totalEstimado = totalEstimado.add(valor);
            if (item.categoriaId() != null) {
                somar(categoriasSomadas, item.categoriaId(), item.categoriaNome(), valor);
            } else {
                somar(gruposSomados, item.grupoOrcamentarioId(), item.grupoOrcamentarioNome(), valor);
            }
        }

        var totaisPorCategoria = ordenar(categoriasSomadas)
                .map(total -> new PrevisoesGastosResponse.TotalPorCategoria(total.id(), total.nome(),
                        total.valor().toPlainString()))
                .toList();
        var totaisPorGrupo = ordenar(gruposSomados)
                .map(total -> new PrevisoesGastosResponse.TotalPorGrupoOrcamentario(total.id(), total.nome(),
                        total.valor().toPlainString()))
                .toList();
        return new PrevisoesGastosResponse(itens, totalEstimado.toPlainString(), totaisPorCategoria, totaisPorGrupo);
    }

    public PrevisaoGastoResponse buscar(Long usuarioId, Long id) {
        return repository.findByIdAndUsuarioId(id, usuarioId).map(PrevisaoGastoResponse::de)
                .orElseThrow(() -> new PrevisaoGastoNaoEncontradaException(id));
    }

    @Transactional
    public PrevisaoGastoResponse criar(Long usuarioId, PrevisaoGastoRequest request) {
        var categoria = buscarCategoria(usuarioId, request.categoriaId());
        var grupo = buscarGrupo(usuarioId, request.grupoOrcamentarioId());
        return salvar(new PrevisaoGasto(usuarioId, categoria, grupo, request), "Previsão de gasto criada");
    }

    @Transactional
    public PrevisaoGastoResponse atualizar(Long usuarioId, Long id, PrevisaoGastoRequest request) {
        var previsao = repository.buscarParaAlterar(id, usuarioId)
                .orElseThrow(() -> new PrevisaoGastoNaoEncontradaException(id));
        var categoria = buscarCategoria(usuarioId, request.categoriaId());
        var grupo = buscarGrupo(usuarioId, request.grupoOrcamentarioId());
        previsao.atualizar(categoria, grupo, request);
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
        if (categoriaId == null) {
            return null;
        }
        return categorias.findByIdAndUsuarioId(categoriaId, usuarioId)
                .orElseThrow(() -> new CategoriaNaoEncontradaException(categoriaId));
    }

    private GrupoOrcamentario buscarGrupo(Long usuarioId, Long grupoId) {
        if (grupoId == null) {
            return null;
        }
        return grupos.buscarReferencia(grupoId, usuarioId)
                .orElseThrow(() -> new GrupoOrcamentarioNaoEncontradoException(grupoId));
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
                if ("fk_previsoes_gastos_grupo_usuario".equals(violacao.getConstraintName())) {
                    throw new GrupoOrcamentarioNaoEncontradoException(previsao.getGrupoOrcamentario().getId());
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

    private void somar(Map<Long, TotalClassificacao> totais, Long id, String nome, BigDecimal valor) {
        totais.compute(id, (chave, total) ->
                new TotalClassificacao(chave, nome, total == null ? valor : total.valor().add(valor)));
    }

    private Stream<TotalClassificacao> ordenar(Map<Long, TotalClassificacao> totais) {
        return totais.values().stream()
                .sorted(Comparator.comparing(TotalClassificacao::valor).reversed().thenComparing(TotalClassificacao::id));
    }

    private record TotalClassificacao(Long id, String nome, BigDecimal valor) {
    }
}
