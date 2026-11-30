package br.com.financas.backend.transacao;

import java.util.ArrayList;
import java.util.List;

import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.CategoriaRepository;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional(readOnly = true)
public class TransacaoService {

    private static final Logger log = LoggerFactory.getLogger(TransacaoService.class);

    private final TransacaoRepository repository;
    private final CategoriaRepository categorias;

    public TransacaoService(TransacaoRepository repository, CategoriaRepository categorias) {
        this.repository = repository;
        this.categorias = categorias;
    }

    public PaginaTransacoesResponse listar(Long usuarioId, FiltroTransacoes filtro) {
        var direcao = filtro.direcao();
        var ordem = switch (filtro.ordenarPor()) {
            case DATA -> new Sort.Order(direcao, "data");
            case CATEGORIA -> new Sort.Order(direcao, "categoria.nome").ignoreCase();
            case DESCRICAO -> new Sort.Order(direcao, "descricao").ignoreCase();
            case VALOR -> new Sort.Order(direcao, "valor");
        };
        var pagina = PageRequest.of(filtro.pagina(), filtro.tamanho(), Sort.by(ordem, new Sort.Order(direcao, "id")));
        return PaginaTransacoesResponse.de(repository.findAll(filtrar(usuarioId, filtro), pagina));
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

    private Specification<Transacao> filtrar(Long usuarioId, FiltroTransacoes filtro) {
        return (transacao, consulta, criterios) -> {
            List<Predicate> condicoes = new ArrayList<>();
            condicoes.add(criterios.equal(transacao.get("usuarioId"), usuarioId));
            if (filtro.dataInicio() != null) {
                condicoes.add(criterios.greaterThanOrEqualTo(transacao.get("data"), filtro.dataInicio()));
            }
            if (filtro.dataFim() != null) {
                condicoes.add(criterios.lessThanOrEqualTo(transacao.get("data"), filtro.dataFim()));
            }
            if (filtro.categoriaId() != null) {
                condicoes.add(criterios.equal(transacao.get("categoriaId"), filtro.categoriaId()));
            }
            if (filtro.descricao() != null) {
                var descricao = criterios.lower(transacao.get("descricao"));
                var trecho = criterios.lower(((HibernateCriteriaBuilder) criterios).value(filtro.descricao()));
                condicoes.add(criterios.gt(criterios.locate(descricao, trecho), 0));
            }
            if (filtro.operadorValor() != null) {
                condicoes.add(switch (filtro.operadorValor()) {
                    case MENOR -> criterios.lessThan(transacao.get("valor"), filtro.valor());
                    case MAIOR -> criterios.greaterThan(transacao.get("valor"), filtro.valor());
                    case IGUAL -> criterios.equal(transacao.get("valor"), filtro.valor());
                    case ENTRE -> criterios.between(transacao.get("valor"), filtro.valor(), filtro.valorFinal());
                });
            }
            return criterios.and(condicoes.toArray(Predicate[]::new));
        };
    }
}
