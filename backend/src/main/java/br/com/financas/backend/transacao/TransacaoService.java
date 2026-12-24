package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
import br.com.financas.backend.grupo.GrupoOrcamentario;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional(readOnly = true)
public class TransacaoService {

    private static final Logger log = LoggerFactory.getLogger(TransacaoService.class);

    private final TransacaoRepository repository;
    private final CategoriaRepository categorias;
    private final SaldoService saldos;

    public TransacaoService(TransacaoRepository repository, CategoriaRepository categorias, SaldoService saldos) {
        this.repository = repository;
        this.categorias = categorias;
        this.saldos = saldos;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResumoMensalTransacoesResponse resumirMes(Long usuarioId, String competencia) {
        var hoje = DataSaldo.hoje();
        var mes = competencia == null ? YearMonth.from(hoje) : YearMonth.parse(competencia);
        var totais = repository.somarPorCategoriaNoPeriodo(usuarioId, mes.atDay(1), mes.plusMonths(1).atDay(1));
        var entradas = totais.stream().map(TransacaoRepository.TotaisPorCategoria::getEntradas)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var saidas = totais.stream().map(TransacaoRepository.TotaisPorCategoria::getSaidas)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var gastos = totais.stream().filter(total -> total.getGastoLiquido().signum() > 0).limit(5)
                .map(total -> new ResumoMensalTransacoesResponse.GastoCategoria(total.getCategoriaId(),
                        total.getCategoriaNome(), decimal(total.getGastoLiquido())))
                .toList();
        var saldo = new ResumoMensalTransacoesResponse.SaldoAtual(hoje, decimal(saldos.calcular(usuarioId, hoje)));
        return new ResumoMensalTransacoesResponse(mes.toString(), saldo, decimal(entradas), decimal(saidas),
                decimal(entradas.subtract(saidas)), gastos);
    }

    private static String decimal(BigDecimal valor) {
        return valor.setScale(2).toPlainString();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaginaTransacoesResponse listar(Long usuarioId, ConsultaTransacoes consulta) {
        var direcao = consulta.direcao();
        var ordem = switch (consulta.ordenarPor()) {
            case DATA -> new Sort.Order(direcao, "data");
            case CATEGORIA -> new Sort.Order(direcao, "categoria.nome").ignoreCase();
            case DESCRICAO -> new Sort.Order(direcao, "descricao").ignoreCase();
            case VALOR -> new Sort.Order(direcao, "valor");
        };
        var pagina = PageRequest.of(consulta.pagina(), consulta.tamanho(), Sort.by(ordem, new Sort.Order(direcao, "id")));
        var filtro = filtrar(usuarioId, consulta.filtros());
        var resultado = repository.findAll(filtro, pagina);
        var dataSaldo = DataSaldo.dosFiltros(consulta.filtros());
        var variacao = dataSaldo == null || dataSaldo.inicioPeriodo() == null ? null
                : new PaginaTransacoesResponse.VariacaoSaldo(dataSaldo.inicioPeriodo(), dataSaldo.data(),
                        decimal(repository.somarFiltradas(filtro)));
        return PaginaTransacoesResponse.de(resultado, calcularSaldo(usuarioId, dataSaldo), variacao);
    }

    private PaginaTransacoesResponse.Saldo calcularSaldo(Long usuarioId, DataSaldo dataSaldo) {
        if (dataSaldo == null) {
            return null;
        }
        var valor = saldos.calcular(usuarioId, dataSaldo.data());
        return new PaginaTransacoesResponse.Saldo(dataSaldo.data(), decimal(valor), dataSaldo.atual());
    }

    public TransacaoResponse buscar(Long usuarioId, Long id) {
        return TransacaoResponse.de(encontrar(usuarioId, id));
    }

    @Transactional
    public TransacaoResponse criar(Long usuarioId, TransacaoRequest request) {
        verificarCategoria(usuarioId, request.categoriaId());
        var transacao = new Transacao(usuarioId, request.data(), request.categoriaId(), request.descricao(), request.valor());
        return salvar(transacao, "Transação criada");
    }

    @Transactional
    public TransacaoResponse atualizar(Long usuarioId, Long id, TransacaoRequest request) {
        Transacao transacao = encontrar(usuarioId, id);
        verificarCategoria(usuarioId, request.categoriaId());
        transacao.atualizar(request.data(), request.categoriaId(), request.descricao(), request.valor());
        return salvar(transacao, "Transação atualizada");
    }

    @Transactional
    public void excluir(Long usuarioId, Long id) {
        if (repository.excluirPorIdEUsuario(id, usuarioId) == 0) {
            throw new TransacaoNaoEncontradaException(id);
        }
        registrarAposCommit(id, "Transação excluída");
    }

    private Transacao encontrar(Long usuarioId, Long id) {
        return repository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new TransacaoNaoEncontradaException(id));
    }

    private void verificarCategoria(Long usuarioId, Long categoriaId) {
        if (!categorias.existsByIdAndUsuarioId(categoriaId, usuarioId)) {
            throw new CategoriaNaoEncontradaException(categoriaId);
        }
    }

    private TransacaoResponse salvar(Transacao transacao, String evento) {
        Transacao salva;
        try {
            salva = repository.saveAndFlush(transacao);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao) {
                if ("fk_transacoes_categoria_usuario".equals(violacao.getConstraintName())) {
                    throw new CategoriaNaoEncontradaException(transacao.getCategoriaId());
                }
                if ("fk_transacoes_usuario".equals(violacao.getConstraintName())) {
                    throw new CredentialsExpiredException(null);
                }
            }
            throw exception;
        }
        registrarAposCommit(salva.getId(), evento);
        return TransacaoResponse.de(salva);
    }

    private void registrarAposCommit(Long id, String evento) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue("transacaoId", id).log(evento);
            }
        });
    }

    private Specification<Transacao> filtrar(Long usuarioId, List<FiltroTransacao> filtros) {
        return (transacao, consulta, criterios) -> {
            List<Predicate> condicoes = new ArrayList<>();
            condicoes.add(criterios.equal(transacao.get("usuarioId"), usuarioId));
            for (var filtro : filtros) {
                var condicao = switch (filtro.campo()) {
                    case DATA -> comparar(criterios, transacao.get("data"), filtro.operacao(), LocalDate.parse(filtro.valor()));
                    case VALOR -> comparar(criterios, transacao.get("valor"), filtro.operacao(), new BigDecimal(filtro.valor()));
                    case DESCRICAO -> compararTexto((HibernateCriteriaBuilder) criterios, transacao.get("descricao"), filtro);
                    case CATEGORIA -> compararTexto((HibernateCriteriaBuilder) criterios, transacao.get("categoria").get("nome"), filtro);
                    case GRUPO_ORCAMENTARIO -> {
                        var vinculos = consulta.subquery(Integer.class);
                        var grupo = vinculos.from(GrupoOrcamentario.class);
                        var categoriaDoGrupo = grupo.join("categorias");
                        vinculos.select(criterios.literal(1)).where(
                                criterios.equal(grupo.get("usuarioId"), usuarioId),
                                criterios.equal(categoriaDoGrupo.get("id"), transacao.get("categoriaId")),
                                compararTexto((HibernateCriteriaBuilder) criterios, grupo.get("nome"), filtro));
                        yield criterios.exists(vinculos);
                    }
                };
                condicoes.add(filtro.negar() ? condicao.not() : condicao);
            }
            return criterios.and(condicoes.toArray(Predicate[]::new));
        };
    }

    private <T extends Comparable<? super T>> Predicate comparar(CriteriaBuilder criterios, Expression<T> campo,
            FiltroTransacao.Operacao operacao, T valor) {
        return switch (operacao) {
            case IGUAL -> criterios.equal(campo, valor);
            case MAIOR -> criterios.greaterThan(campo, valor);
            case MENOR -> criterios.lessThan(campo, valor);
            case MAIOR_OU_IGUAL -> criterios.greaterThanOrEqualTo(campo, valor);
            case MENOR_OU_IGUAL -> criterios.lessThanOrEqualTo(campo, valor);
            case CONTEM -> throw new IllegalArgumentException();
        };
    }

    private Predicate compararTexto(HibernateCriteriaBuilder criterios, Expression<String> campo, FiltroTransacao filtro) {
        var texto = criterios.lower(campo);
        var valor = criterios.lower(criterios.value(filtro.valor()));
        return filtro.operacao() == FiltroTransacao.Operacao.CONTEM
                ? criterios.gt(criterios.locate(texto, valor), 0) : criterios.equal(texto, valor);
    }
}
