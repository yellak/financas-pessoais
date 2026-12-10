package br.com.financas.backend.grupo;

import java.util.List;
import java.util.stream.Collectors;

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
public class GrupoOrcamentarioService {

    private static final Logger log = LoggerFactory.getLogger(GrupoOrcamentarioService.class);

    private final GrupoOrcamentarioRepository repository;
    private final CategoriaRepository categorias;

    public GrupoOrcamentarioService(GrupoOrcamentarioRepository repository, CategoriaRepository categorias) {
        this.repository = repository;
        this.categorias = categorias;
    }

    public List<GrupoOrcamentarioResponse> listar(Long usuarioId) {
        return repository.findAllByUsuarioIdOrderByNomeAscIdAsc(usuarioId).stream()
                .map(GrupoOrcamentarioResponse::de).toList();
    }

    public GrupoOrcamentarioResponse buscar(Long usuarioId, Long id) {
        return repository.findByIdAndUsuarioId(id, usuarioId).map(GrupoOrcamentarioResponse::de)
                .orElseThrow(() -> new GrupoOrcamentarioNaoEncontradoException(id));
    }

    @Transactional
    public GrupoOrcamentarioResponse criar(Long usuarioId, GrupoOrcamentarioRequest request) {
        var vinculadas = buscarCategorias(usuarioId, request.categoriaIds());
        return salvar(new GrupoOrcamentario(usuarioId, request.nome(), vinculadas), "Grupo orçamentário criado");
    }

    @Transactional
    public GrupoOrcamentarioResponse atualizar(Long usuarioId, Long id, GrupoOrcamentarioRequest request) {
        var grupo = encontrarParaAlterar(usuarioId, id);
        grupo.atualizar(request.nome(), buscarCategorias(usuarioId, request.categoriaIds()));
        return salvar(grupo, "Grupo orçamentário atualizado");
    }

    @Transactional
    public void excluir(Long usuarioId, Long id) {
        repository.delete(encontrarParaAlterar(usuarioId, id));
        try {
            repository.flush();
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao
                    && ("fk_previsoes_gastos_grupo_usuario".equals(violacao.getConstraintName())
                    || "fk_orcamento_despesas_grupo_usuario".equals(violacao.getConstraintName()))) {
                throw new GrupoOrcamentarioEmUsoException();
            }
            throw exception;
        }
        registrarAposCommit(id, "Grupo orçamentário excluído");
    }

    private GrupoOrcamentario encontrarParaAlterar(Long usuarioId, Long id) {
        return repository.buscarParaAlterar(id, usuarioId)
                .orElseThrow(() -> new GrupoOrcamentarioNaoEncontradoException(id));
    }

    private List<Categoria> buscarCategorias(Long usuarioId, List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        var encontradas = categorias.findAllByUsuarioIdAndIdIn(usuarioId, ids);
        if (encontradas.size() != ids.size()) {
            var idsEncontrados = encontradas.stream().map(Categoria::getId).collect(Collectors.toSet());
            for (Long id : ids) {
                if (!idsEncontrados.contains(id)) throw new CategoriaNaoEncontradaException(id);
            }
        }
        return encontradas;
    }

    private GrupoOrcamentarioResponse salvar(GrupoOrcamentario grupo, String evento) {
        GrupoOrcamentario salvo;
        try {
            salvo = repository.saveAndFlush(grupo);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao) {
                if ("uk_grupos_orcamentarios_usuario_nome".equals(violacao.getConstraintName())) {
                    throw new NomeGrupoOrcamentarioDuplicadoException();
                }
                if ("fk_grupo_orcamentario_categorias_categoria".equals(violacao.getConstraintName())) {
                    throw new CategoriasDoGrupoIndisponiveisException();
                }
                if ("fk_grupos_orcamentarios_usuario".equals(violacao.getConstraintName())) {
                    throw new CredentialsExpiredException(null);
                }
            }
            throw exception;
        }
        registrarAposCommit(salvo.getId(), evento);
        return GrupoOrcamentarioResponse.de(salvo);
    }

    private void registrarAposCommit(Long id, String evento) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue("grupoOrcamentarioId", id).log(evento);
            }
        });
    }
}
