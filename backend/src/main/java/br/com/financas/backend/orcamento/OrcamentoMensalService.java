package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import br.com.financas.backend.categoria.Categoria;
import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
import br.com.financas.backend.grupo.GrupoOrcamentario;
import br.com.financas.backend.grupo.GrupoOrcamentarioNaoEncontradoException;
import br.com.financas.backend.grupo.GrupoOrcamentarioRepository;
import br.com.financas.backend.orcamento.AcompanhamentoOrcamentoResponse.Classificacao;
import br.com.financas.backend.orcamento.AcompanhamentoOrcamentoResponse.Tipo;
import br.com.financas.backend.transacao.TransacaoRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static br.com.financas.backend.orcamento.OrcamentoNaoEncontradoException.Recurso.CLASSIFICACAO;
import static br.com.financas.backend.orcamento.OrcamentoNaoEncontradoException.Recurso.DESPESA;
import static br.com.financas.backend.orcamento.OrcamentoNaoEncontradoException.Recurso.ENTRADA;
import static br.com.financas.backend.orcamento.OrcamentoNaoEncontradoException.Recurso.ORCAMENTO;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class OrcamentoMensalService {

    private static final Logger log = LoggerFactory.getLogger(OrcamentoMensalService.class);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String SQLSTATE_VALOR_NUMERICO_FORA_DO_INTERVALO = "22003";

    private final OrcamentoMensalRepository orcamentos;
    private final OrcamentoEntradaRepository entradas;
    private final OrcamentoDespesaRepository despesas;
    private final CategoriaRepository categorias;
    private final GrupoOrcamentarioRepository grupos;
    private final TransacaoRepository transacoes;

    public OrcamentoMensalService(OrcamentoMensalRepository orcamentos, OrcamentoEntradaRepository entradas,
            OrcamentoDespesaRepository despesas, CategoriaRepository categorias, GrupoOrcamentarioRepository grupos,
            TransacaoRepository transacoes) {
        this.orcamentos = orcamentos;
        this.entradas = entradas;
        this.despesas = despesas;
        this.categorias = categorias;
        this.grupos = grupos;
        this.transacoes = transacoes;
    }

    public List<OrcamentoMensalResponse.Resumo> listar(Long usuarioId, Integer ano) {
        var lista = ano == null
                ? orcamentos.findAllByUsuarioIdOrderByCompetenciaDesc(usuarioId)
                : orcamentos.findAllByUsuarioIdAndCompetenciaBetweenOrderByCompetenciaDesc(usuarioId,
                        LocalDate.of(ano, 1, 1), LocalDate.of(ano, 12, 1));
        if (lista.isEmpty()) {
            return List.of();
        }
        var ids = lista.stream().map(OrcamentoMensal::getId).toList();
        var entradasPorOrcamento = entradas.findAllByUsuarioIdAndOrcamentoIdIn(usuarioId, ids).stream()
                .collect(Collectors.toMap(OrcamentoEntrada::getOrcamentoId, OrcamentoEntrada::getValor, BigDecimal::add));
        var despesasPorOrcamento = despesas.findAllByUsuarioIdAndOrcamentoIdIn(usuarioId, ids).stream()
                .collect(Collectors.groupingBy(OrcamentoDespesa::getOrcamentoId));
        return lista.stream().map(orcamento -> {
            var totalEntradas = entradasPorOrcamento.getOrDefault(orcamento.getId(), ZERO);
            var totalDespesas = somarDespesas(despesasPorOrcamento.getOrDefault(orcamento.getId(), List.of()),
                    totalEntradas);
            return new OrcamentoMensalResponse.Resumo(orcamento.getId(), orcamento.getCompetencia().toString(),
                    totalEntradas.toPlainString(), totalDespesas.toPlainString(),
                    totalEntradas.subtract(totalDespesas).toPlainString());
        }).toList();
    }

    public OrcamentoMensalResponse buscar(Long usuarioId, Long id) {
        return detalhar(usuarioId, encontrarOrcamento(usuarioId, id));
    }

    public AcompanhamentoOrcamentoResponse acompanhar(Long usuarioId, String competencia) {
        var mes = YearMonth.parse(competencia);
        var inicio = mes.atDay(1);
        var orcamento = orcamentos.findByUsuarioIdAndCompetencia(usuarioId, inicio);
        if (orcamento.isEmpty()) {
            return new AcompanhamentoOrcamentoResponse(competencia, null, List.of());
        }

        var orcamentoId = orcamento.get().getId();
        var itensPlanejados = despesas.findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(usuarioId, orcamentoId);
        if (itensPlanejados.isEmpty()) {
            return new AcompanhamentoOrcamentoResponse(competencia, orcamentoId, List.of());
        }

        var totalEntradas = entradas.somar(usuarioId, orcamentoId);
        var previstos = itensPlanejados.stream().collect(Collectors.toMap(OrcamentoMensalService::classificar,
                despesa -> despesa.calcularValor(totalEntradas), BigDecimal::add));
        var gastosLiquidosPorCategoria = transacoes
                .somarPorCategoriaNoPeriodo(usuarioId, inicio, mes.plusMonths(1).atDay(1)).stream()
                .collect(Collectors.toMap(TransacaoRepository.TotaisPorCategoria::getCategoriaId,
                        TransacaoRepository.TotaisPorCategoria::getGastoLiquido));
        var gruposPlanejados = previstos.keySet().stream().filter(item -> item.tipo() == Tipo.GRUPO_ORCAMENTARIO)
                .map(Classificacao::id).toList();
        var gastosLiquidosPorGrupo = gruposPlanejados.isEmpty() ? Map.<Long, BigDecimal>of()
                : grupos.buscarVinculos(usuarioId, gruposPlanejados).stream().collect(Collectors.toMap(
                        GrupoOrcamentarioRepository.VinculoCategoria::getGrupoId,
                        vinculo -> gastosLiquidosPorCategoria.getOrDefault(vinculo.getCategoriaId(), ZERO),
                        BigDecimal::add));

        var itens = previstos.entrySet().stream().map(item -> {
            var classificacao = item.getKey();
            var gastosLiquidos = classificacao.tipo() == Tipo.CATEGORIA
                    ? gastosLiquidosPorCategoria : gastosLiquidosPorGrupo;
            var realizado = gastosLiquidos.getOrDefault(classificacao.id(), ZERO).max(ZERO);
            return new Consumo(classificacao, item.getValue(), realizado);
        }).sorted(Consumo.ORDEM).map(Consumo::paraResposta).toList();
        return new AcompanhamentoOrcamentoResponse(competencia, orcamentoId, itens);
    }

    public List<TransacaoAcompanhamentoResponse> listarTransacoes(Long usuarioId, Long orcamentoId, Tipo tipo,
            Long classificacaoId) {
        var mes = encontrarOrcamento(usuarioId, orcamentoId).getCompetencia();
        boolean constaNoOrcamento = switch (tipo) {
            case CATEGORIA ->
                despesas.existsByUsuarioIdAndOrcamentoIdAndCategoria_Id(usuarioId, orcamentoId, classificacaoId);
            case GRUPO_ORCAMENTARIO ->
                despesas.existsByUsuarioIdAndOrcamentoIdAndGrupoOrcamentario_Id(usuarioId, orcamentoId, classificacaoId);
        };
        if (!constaNoOrcamento) {
            throw new OrcamentoNaoEncontradoException(CLASSIFICACAO, classificacaoId);
        }
        var categoriasIncluidas = tipo == Tipo.CATEGORIA ? List.of(classificacaoId)
                : grupos.buscarVinculos(usuarioId, List.of(classificacaoId)).stream()
                        .map(GrupoOrcamentarioRepository.VinculoCategoria::getCategoriaId).toList();
        if (categoriasIncluidas.isEmpty()) {
            return List.of();
        }
        return transacoes.listarPorCategoriasNoPeriodo(usuarioId, mes.atDay(1), mes.plusMonths(1).atDay(1),
                categoriasIncluidas).stream().map(TransacaoAcompanhamentoResponse::de).toList();
    }

    private static Classificacao classificar(OrcamentoDespesa despesa) {
        var categoria = despesa.getCategoria();
        if (categoria != null) {
            return new Classificacao(Tipo.CATEGORIA, categoria.getId(), categoria.getNome());
        }
        var grupo = despesa.getGrupoOrcamentario();
        return new Classificacao(Tipo.GRUPO_ORCAMENTARIO, grupo.getId(), grupo.getNome());
    }

    private record Consumo(Classificacao classificacao, BigDecimal previsto, BigDecimal realizado) {

        private static final Comparator<Consumo> ORDEM = Comparator.comparingInt(Consumo::prioridade)
                // Com limites positivos, o produto cruzado ordena os percentuais sem arredondamento.
                .thenComparing((a, b) -> b.realizado.multiply(a.previsto).compareTo(a.realizado.multiply(b.previsto)))
                .thenComparing(consumo -> consumo.previsto.subtract(consumo.realizado))
                .thenComparing(consumo -> consumo.classificacao.tipo())
                .thenComparing(consumo -> consumo.classificacao.id());

        private int prioridade() {
            if (previsto.signum() > 0) return 1;
            return realizado.signum() > 0 ? 0 : 2;
        }

        private AcompanhamentoOrcamentoResponse.Item paraResposta() {
            var percentual = previsto.signum() == 0 ? null
                    : realizado.movePointRight(2).divide(previsto, 2, RoundingMode.HALF_UP).toPlainString();
            return new AcompanhamentoOrcamentoResponse.Item(classificacao, previsto.toPlainString(),
                    realizado.setScale(2).toPlainString(), percentual, realizado.compareTo(previsto) > 0);
        }
    }

    @Transactional
    public OrcamentoMensalResponse criar(Long usuarioId, OrcamentoMensalRequest request) {
        var competencia = YearMonth.parse(request.competencia());
        OrcamentoMensal orcamento;
        try {
            orcamento = orcamentos.saveAndFlush(new OrcamentoMensal(usuarioId, competencia));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao) {
                if ("uk_orcamentos_mensais_usuario_competencia".equals(violacao.getConstraintName())) {
                    throw new CompetenciaOrcamentoDuplicadaException(competencia);
                }
                if ("fk_orcamentos_mensais_usuario".equals(violacao.getConstraintName())) {
                    throw new CredentialsExpiredException(null);
                }
            }
            throw exception;
        }
        registrarAposCommit("Orçamento mensal criado", orcamento.getId(), "usuarioId", usuarioId);
        if (Boolean.TRUE.equals(request.importarGastosPrevistos()) && copiarPrevisoes(usuarioId, orcamento.getId()) > 0) {
            return detalhar(usuarioId, orcamento);
        }
        return detalhar(orcamento, List.of(), List.of());
    }

    @Transactional
    public void excluir(Long usuarioId, Long id) {
        orcamentos.delete(bloquearOrcamento(usuarioId, id));
        registrarAposCommit("Orçamento mensal excluído", id, "usuarioId", usuarioId);
    }

    public OrcamentoEntradaResponse buscarEntrada(Long usuarioId, Long orcamentoId, Long id) {
        return OrcamentoEntradaResponse.de(encontrarEntrada(usuarioId, orcamentoId, id));
    }

    @Transactional
    public OrcamentoEntradaResponse criarEntrada(Long usuarioId, Long orcamentoId, OrcamentoEntradaRequest request) {
        bloquearOrcamento(usuarioId, orcamentoId);
        var categoria = encontrarCategoria(usuarioId, request.categoriaId());
        var entrada = new OrcamentoEntrada(usuarioId, orcamentoId, categoria, request.valor());
        return salvarEntrada(entrada, orcamentoId, "Entrada de orçamento criada");
    }

    @Transactional
    public OrcamentoEntradaResponse atualizarEntrada(Long usuarioId, Long orcamentoId, Long id,
            OrcamentoEntradaRequest request) {
        bloquearOrcamento(usuarioId, orcamentoId);
        var entrada = encontrarEntrada(usuarioId, orcamentoId, id);
        entrada.atualizar(encontrarCategoria(usuarioId, request.categoriaId()), request.valor());
        return salvarEntrada(entrada, orcamentoId, "Entrada de orçamento atualizada");
    }

    @Transactional
    public void excluirEntrada(Long usuarioId, Long orcamentoId, Long id) {
        bloquearOrcamento(usuarioId, orcamentoId);
        entradas.delete(encontrarEntrada(usuarioId, orcamentoId, id));
        registrarAposCommit("Entrada de orçamento excluída", orcamentoId, "entradaId", id);
    }

    public OrcamentoDespesaResponse buscarDespesa(Long usuarioId, Long orcamentoId, Long id) {
        var despesa = encontrarDespesa(usuarioId, orcamentoId, id);
        return OrcamentoDespesaResponse.de(despesa, entradas.somar(usuarioId, orcamentoId));
    }

    @Transactional
    public OrcamentoDespesaResponse criarDespesa(Long usuarioId, Long orcamentoId, OrcamentoDespesaRequest request) {
        bloquearOrcamento(usuarioId, orcamentoId);
        var categoria = request.categoriaId() == null ? null : encontrarCategoria(usuarioId, request.categoriaId());
        var grupo = buscarGrupo(usuarioId, request.grupoOrcamentarioId());
        var despesa = new OrcamentoDespesa(usuarioId, orcamentoId, categoria, grupo, request);
        return salvarDespesa(despesa, usuarioId, orcamentoId, "Despesa de orçamento criada");
    }

    @Transactional
    public OrcamentoMensalResponse.Importacao importarPrevisoes(Long usuarioId, Long orcamentoId) {
        var orcamento = bloquearOrcamento(usuarioId, orcamentoId);
        int quantidade = copiarPrevisoes(usuarioId, orcamentoId);
        return new OrcamentoMensalResponse.Importacao(quantidade, detalhar(usuarioId, orcamento));
    }

    @Transactional
    public OrcamentoDespesaResponse atualizarDespesa(Long usuarioId, Long orcamentoId, Long id,
            OrcamentoDespesaRequest request) {
        bloquearOrcamento(usuarioId, orcamentoId);
        var despesa = encontrarDespesa(usuarioId, orcamentoId, id);
        var categoria = request.categoriaId() == null ? null : encontrarCategoria(usuarioId, request.categoriaId());
        var grupo = buscarGrupo(usuarioId, request.grupoOrcamentarioId());
        despesa.atualizar(categoria, grupo, request);
        return salvarDespesa(despesa, usuarioId, orcamentoId, "Despesa de orçamento atualizada");
    }

    @Transactional
    public void excluirDespesa(Long usuarioId, Long orcamentoId, Long id) {
        bloquearOrcamento(usuarioId, orcamentoId);
        despesas.delete(encontrarDespesa(usuarioId, orcamentoId, id));
        registrarAposCommit("Despesa de orçamento excluída", orcamentoId, "despesaId", id);
    }

    private OrcamentoMensal bloquearOrcamento(Long usuarioId, Long id) {
        return orcamentos.buscarParaAlterar(id, usuarioId)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException(ORCAMENTO, id));
    }

    private OrcamentoMensal encontrarOrcamento(Long usuarioId, Long id) {
        return orcamentos.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException(ORCAMENTO, id));
    }

    private OrcamentoEntrada encontrarEntrada(Long usuarioId, Long orcamentoId, Long id) {
        return entradas.findByUsuarioIdAndOrcamentoIdAndId(usuarioId, orcamentoId, id)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException(ENTRADA, id));
    }

    private OrcamentoDespesa encontrarDespesa(Long usuarioId, Long orcamentoId, Long id) {
        return despesas.findByUsuarioIdAndOrcamentoIdAndId(usuarioId, orcamentoId, id)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException(DESPESA, id));
    }

    private Categoria encontrarCategoria(Long usuarioId, Long categoriaId) {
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

    private int copiarPrevisoes(Long usuarioId, Long orcamentoId) {
        int quantidade;
        try {
            quantidade = despesas.importarPrevisoes(usuarioId, orcamentoId);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getMostSpecificCause() instanceof SQLException erroSql
                    && SQLSTATE_VALOR_NUMERICO_FORA_DO_INTERVALO.equals(erroSql.getSQLState())) {
                throw new LimiteImportacaoPrevisoesException();
            }
            throw exception;
        }
        if (quantidade > 0) {
            registrarAposCommit("Gastos previstos importados", orcamentoId, "despesasImportadas", quantidade);
        }
        return quantidade;
    }

    private OrcamentoEntradaResponse salvarEntrada(OrcamentoEntrada entrada, Long orcamentoId, String evento) {
        var salva = salvarLancamento(() -> entradas.saveAndFlush(entrada), entrada.getCategoria().getId(), null);
        registrarAposCommit(evento, orcamentoId, "entradaId", salva.getId());
        return OrcamentoEntradaResponse.de(salva);
    }

    private OrcamentoDespesaResponse salvarDespesa(OrcamentoDespesa despesa, Long usuarioId, Long orcamentoId,
            String evento) {
        var categoria = despesa.getCategoria();
        var grupo = despesa.getGrupoOrcamentario();
        var salva = salvarLancamento(() -> despesas.saveAndFlush(despesa),
                categoria == null ? null : categoria.getId(), grupo == null ? null : grupo.getId());
        registrarAposCommit(evento, orcamentoId, "despesaId", salva.getId());
        return OrcamentoDespesaResponse.de(salva, entradas.somar(usuarioId, orcamentoId));
    }

    private <T> T salvarLancamento(Supplier<T> salvar, Long categoriaId, Long grupoId) {
        try {
            return salvar.get();
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao) {
                if ("fk_orcamento_entradas_categoria_usuario".equals(violacao.getConstraintName())
                        || "fk_orcamento_despesas_categoria_usuario".equals(violacao.getConstraintName())) {
                    throw new CategoriaNaoEncontradaException(categoriaId);
                }
                if ("fk_orcamento_despesas_grupo_usuario".equals(violacao.getConstraintName())) {
                    throw new GrupoOrcamentarioNaoEncontradoException(grupoId);
                }
            }
            throw exception;
        }
    }

    private OrcamentoMensalResponse detalhar(Long usuarioId, OrcamentoMensal orcamento) {
        Long id = orcamento.getId();
        return detalhar(orcamento, entradas.findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(usuarioId, id),
                despesas.findAllByUsuarioIdAndOrcamentoIdOrderByIdAsc(usuarioId, id));
    }

    private OrcamentoMensalResponse detalhar(OrcamentoMensal orcamento, List<OrcamentoEntrada> entradas,
            List<OrcamentoDespesa> despesas) {
        var totalEntradas = entradas.stream().map(OrcamentoEntrada::getValor).reduce(ZERO, BigDecimal::add);
        var totalDespesas = somarDespesas(despesas, totalEntradas);
        return new OrcamentoMensalResponse(orcamento.getId(), orcamento.getCompetencia().toString(),
                totalEntradas.toPlainString(), totalDespesas.toPlainString(),
                totalEntradas.subtract(totalDespesas).toPlainString(),
                entradas.stream().map(OrcamentoEntradaResponse::de).toList(),
                despesas.stream().map(despesa -> OrcamentoDespesaResponse.de(despesa, totalEntradas)).toList());
    }

    private BigDecimal somarDespesas(List<OrcamentoDespesa> despesas, BigDecimal totalEntradas) {
        return despesas.stream().map(despesa -> despesa.calcularValor(totalEntradas)).reduce(ZERO, BigDecimal::add);
    }

    private void registrarAposCommit(String evento, Long orcamentoId, String chave, Number valor) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue("orcamentoId", orcamentoId).addKeyValue(chave, valor).log(evento);
            }
        });
    }
}
