package br.com.financas.backend.common;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import br.com.financas.backend.categoria.CategoriaEmUsoException;
import br.com.financas.backend.categoria.CategoriaNaoEncontradaException;
import br.com.financas.backend.categoria.NomeCategoriaDuplicadoException;
import br.com.financas.backend.capitalreservado.CapitalReservadoNaoEncontradoException;
import br.com.financas.backend.capitalreservado.PropositoComReservasPendentesException;
import br.com.financas.backend.capitalreservado.PropositoComSaldoPositivoException;
import br.com.financas.backend.distribuicao.DistribuicaoGastoNaoEncontradoException;
import br.com.financas.backend.grupo.CategoriasDoGrupoIndisponiveisException;
import br.com.financas.backend.grupo.GrupoOrcamentarioEmUsoException;
import br.com.financas.backend.grupo.GrupoOrcamentarioNaoEncontradoException;
import br.com.financas.backend.grupo.NomeGrupoOrcamentarioDuplicadoException;
import br.com.financas.backend.orcamento.CompetenciaOrcamentoDuplicadaException;
import br.com.financas.backend.orcamento.LimiteImportacaoPrevisoesException;
import br.com.financas.backend.orcamento.OrcamentoNaoEncontradoException;
import br.com.financas.backend.previsao.PrevisaoGastoNaoEncontradaException;
import br.com.financas.backend.transacao.ImportacaoOfxException;
import br.com.financas.backend.transacao.TransacaoNaoEncontradaException;
import br.com.financas.backend.usuario.ConviteCadastroInvalidoException;
import br.com.financas.backend.usuario.EmailUsuarioDuplicadoException;
import br.com.financas.backend.usuario.LimiteTentativasExcedidoException;
import br.com.financas.backend.usuario.UsuarioNaoEncontradoException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.MessageSource;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.LocaleResolver;

@RestControllerAdvice
public class ApiExceptionHandler {

    private final MessageSource mensagens;
    private final LocaleResolver idiomas;

    public ApiExceptionHandler(MessageSource mensagens, LocaleResolver idiomas) {
        this.mensagens = mensagens;
        this.idiomas = idiomas;
    }

    @ExceptionHandler(CategoriaNaoEncontradaException.class)
    public ProblemDetail naoEncontrada(CategoriaNaoEncontradaException exception, Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "CATEGORIA_NAO_ENCONTRADA", "categoria.naoEncontrada",
                locale, exception.getId().toString());
    }

    @ExceptionHandler(NomeCategoriaDuplicadoException.class)
    public ProblemDetail nomeDuplicado(Locale locale) {
        return problema(HttpStatus.CONFLICT, "CATEGORIA_NOME_DUPLICADO", "categoria.nomeDuplicado", locale);
    }

    @ExceptionHandler(CategoriaEmUsoException.class)
    public ProblemDetail categoriaEmUso(Locale locale) {
        return problema(HttpStatus.CONFLICT, "CATEGORIA_EM_USO", "categoria.emUso", locale);
    }

    @ExceptionHandler(TransacaoNaoEncontradaException.class)
    public ProblemDetail transacaoNaoEncontrada(TransacaoNaoEncontradaException exception, Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "TRANSACAO_NAO_ENCONTRADA", "transacao.naoEncontrada",
                locale, exception.getId().toString());
    }

    @ExceptionHandler(ImportacaoOfxException.class)
    public ProblemDetail importacaoOfx(ImportacaoOfxException exception, Locale locale) {
        return switch (exception.getMotivo()) {
            case ARQUIVO_INVALIDO -> arquivoOfxInvalido(locale);
            case MUITOS_LANCAMENTOS -> problema(HttpStatus.BAD_REQUEST, "OFX_LIMITE_LANCAMENTOS",
                    "transacao.importacao.limiteLancamentos", locale);
            case MOEDA_INCOMPATIVEL -> problema(HttpStatus.BAD_REQUEST, "OFX_MOEDA_INCOMPATIVEL",
                    "transacao.importacao.moedaIncompativel", locale);
            case CORRECAO_INCOMPATIVEL -> problema(HttpStatus.BAD_REQUEST, "OFX_CORRECAO_INCOMPATIVEL",
                    "transacao.importacao.correcaoIncompativel", locale);
            case REVISAO_INDISPONIVEL -> problema(HttpStatus.NOT_FOUND, "OFX_REVISAO_INDISPONIVEL",
                    "transacao.importacao.revisaoIndisponivel", locale);
            case LOTE_INCOMPLETO -> problema(HttpStatus.BAD_REQUEST, "OFX_LOTE_INCOMPLETO",
                    "transacao.importacao.loteIncompleto", locale);
            case REMOCOES_INVALIDAS -> problema(HttpStatus.BAD_REQUEST, "OFX_REMOCOES_INVALIDAS",
                    "transacao.importacao.remocoesInvalidas", locale);
        };
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail arquivoOfxInvalido(Locale locale) {
        return problema(HttpStatus.BAD_REQUEST, "OFX_ARQUIVO_INVALIDO", "transacao.importacao.arquivoInvalido", locale);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail arquivoGrandeDemais(Locale locale) {
        return problema(HttpStatus.CONTENT_TOO_LARGE, "ARQUIVO_GRANDE_DEMAIS", "erro.arquivoGrandeDemais", locale);
    }

    @ExceptionHandler(PrevisaoGastoNaoEncontradaException.class)
    public ProblemDetail previsaoNaoEncontrada(PrevisaoGastoNaoEncontradaException exception, Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "PREVISAO_GASTO_NAO_ENCONTRADA", "previsao.naoEncontrada",
                locale, exception.getId().toString());
    }

    @ExceptionHandler(DistribuicaoGastoNaoEncontradoException.class)
    public ProblemDetail distribuicaoGastoNaoEncontrado(DistribuicaoGastoNaoEncontradoException exception, Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "DISTRIBUICAO_GASTO_NAO_ENCONTRADO", "distribuicao.gasto.naoEncontrado",
                locale, exception.getId().toString());
    }

    @ExceptionHandler(CapitalReservadoNaoEncontradoException.class)
    public ProblemDetail capitalReservadoNaoEncontrado(CapitalReservadoNaoEncontradoException exception, Locale locale) {
        var id = exception.getId().toString();
        return switch (exception.getRecurso()) {
            case PROPOSITO -> problema(HttpStatus.NOT_FOUND, "CAPITAL_RESERVADO_PROPOSITO_NAO_ENCONTRADO",
                    "capitalReservado.proposito.naoEncontrado", locale, id);
            case RESERVA -> problema(HttpStatus.NOT_FOUND, "CAPITAL_RESERVADO_RESERVA_NAO_ENCONTRADA",
                    "capitalReservado.reserva.naoEncontrada", locale, id);
        };
    }

    @ExceptionHandler(PropositoComReservasPendentesException.class)
    public ProblemDetail propositoComReservasPendentes(PropositoComReservasPendentesException exception, Locale locale) {
        return problema(HttpStatus.CONFLICT, "CAPITAL_RESERVADO_PROPOSITO_COM_RESERVAS_PENDENTES",
                "capitalReservado.proposito.comReservasPendentes", locale, exception.getId().toString());
    }

    @ExceptionHandler(PropositoComSaldoPositivoException.class)
    public ProblemDetail propositoComSaldoPositivo(PropositoComSaldoPositivoException exception, Locale locale) {
        return problema(HttpStatus.CONFLICT, "CAPITAL_RESERVADO_PROPOSITO_COM_SALDO_POSITIVO",
                "capitalReservado.proposito.comSaldoPositivo", locale, exception.getId().toString());
    }

    @ExceptionHandler(OrcamentoNaoEncontradoException.class)
    public ProblemDetail orcamentoNaoEncontrado(OrcamentoNaoEncontradoException exception, Locale locale) {
        var id = exception.getId().toString();
        return switch (exception.getRecurso()) {
            case ORCAMENTO -> problema(HttpStatus.NOT_FOUND, "ORCAMENTO_NAO_ENCONTRADO", "orcamento.naoEncontrado",
                    locale, id);
            case ENTRADA -> problema(HttpStatus.NOT_FOUND, "ORCAMENTO_ENTRADA_NAO_ENCONTRADA",
                    "orcamento.entrada.naoEncontrada", locale, id);
            case DESPESA -> problema(HttpStatus.NOT_FOUND, "ORCAMENTO_DESPESA_NAO_ENCONTRADA",
                    "orcamento.despesa.naoEncontrada", locale, id);
            case CLASSIFICACAO -> problema(HttpStatus.NOT_FOUND, "ORCAMENTO_CLASSIFICACAO_NAO_ENCONTRADA",
                    "orcamento.classificacao.naoEncontrada", locale);
        };
    }

    @ExceptionHandler(CompetenciaOrcamentoDuplicadaException.class)
    public ProblemDetail competenciaDuplicada(CompetenciaOrcamentoDuplicadaException exception, Locale locale) {
        return problema(HttpStatus.CONFLICT, "ORCAMENTO_COMPETENCIA_DUPLICADA", "orcamento.competencia.duplicada",
                locale, exception.getCompetencia().toString());
    }

    @ExceptionHandler(LimiteImportacaoPrevisoesException.class)
    public ProblemDetail limiteImportacaoPrevisoes(Locale locale) {
        return problema(HttpStatus.CONFLICT, "ORCAMENTO_IMPORTACAO_LIMITE_EXCEDIDO",
                "orcamento.importacao.limiteExcedido", locale);
    }

    @ExceptionHandler(GrupoOrcamentarioNaoEncontradoException.class)
    public ProblemDetail grupoNaoEncontrado(GrupoOrcamentarioNaoEncontradoException exception, Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "GRUPO_ORCAMENTARIO_NAO_ENCONTRADO", "grupoOrcamentario.naoEncontrado",
                locale, exception.getId().toString());
    }

    @ExceptionHandler(NomeGrupoOrcamentarioDuplicadoException.class)
    public ProblemDetail nomeGrupoDuplicado(Locale locale) {
        return problema(HttpStatus.CONFLICT, "GRUPO_ORCAMENTARIO_NOME_DUPLICADO",
                "grupoOrcamentario.nomeDuplicado", locale);
    }

    @ExceptionHandler(GrupoOrcamentarioEmUsoException.class)
    public ProblemDetail grupoEmUso(Locale locale) {
        return problema(HttpStatus.CONFLICT, "GRUPO_ORCAMENTARIO_EM_USO", "grupoOrcamentario.emUso", locale);
    }

    @ExceptionHandler(CategoriasDoGrupoIndisponiveisException.class)
    public ProblemDetail categoriasDoGrupoIndisponiveis(Locale locale) {
        return problema(HttpStatus.CONFLICT, "GRUPO_ORCAMENTARIO_CATEGORIAS_INDISPONIVEIS",
                "grupoOrcamentario.categoriasIndisponiveis", locale);
    }

    @ExceptionHandler(UsuarioNaoEncontradoException.class)
    public ProblemDetail usuarioNaoEncontrado(Locale locale) {
        return problema(HttpStatus.NOT_FOUND, "USUARIO_NAO_ENCONTRADO", "usuario.naoEncontrado", locale);
    }

    @ExceptionHandler(EmailUsuarioDuplicadoException.class)
    public ProblemDetail emailDuplicado(Locale locale) {
        return problema(HttpStatus.CONFLICT, "USUARIO_EMAIL_DUPLICADO", "usuario.emailDuplicado", locale);
    }

    @ExceptionHandler(ConviteCadastroInvalidoException.class)
    public ProblemDetail conviteInvalido(Locale locale) {
        return problema(HttpStatus.FORBIDDEN, "CONVITE_CADASTRO_INVALIDO", "usuario.convite.invalido", locale);
    }

    @ExceptionHandler(LimiteTentativasExcedidoException.class)
    public ProblemDetail limiteTentativas(LimiteTentativasExcedidoException exception, HttpServletRequest requisicao,
            HttpServletResponse resposta) {
        resposta.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(exception.getSegundos()));
        return problema(HttpStatus.TOO_MANY_REQUESTS, "LIMITE_TENTATIVAS_EXCEDIDO", "usuario.limiteTentativas",
                idiomas.resolveLocale(requisicao), exception.getSegundos());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail autenticacaoNecessaria(HttpServletRequest requisicao) {
        return problema(HttpStatus.UNAUTHORIZED, "AUTENTICACAO_NECESSARIA", "erro.autenticacao",
                idiomas.resolveLocale(requisicao));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail acessoNegado(AccessDeniedException exception, HttpServletRequest requisicao) {
        String chave = exception instanceof CsrfException ? "erro.csrf" : "erro.acessoNegado";
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", chave, idiomas.resolveLocale(requisicao));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail conflitoDeDados(Locale locale) {
        return problema(HttpStatus.CONFLICT, "CONFLITO_DADOS", "erro.conflitoDados", locale);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validacao(MethodArgumentNotValidException exception, Locale locale) {
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", "erro.validacao", locale);
        Map<String, String> erros = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(erro -> erros.putIfAbsent(erro.getField(), erro.isBindingFailure()
                        ? mensagens.getMessage("erro.campoTipoInvalido", null, locale) : erro.getDefaultMessage()));
        problema.setProperty("erros", erros);
        return problema;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail requisicaoInvalida(Locale locale) {
        return problema(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", "erro.requisicaoInvalida", locale);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail erroInterno(Exception exception, Locale locale) throws Exception {
        if (exception instanceof ErrorResponse
                || AnnotatedElementUtils.hasAnnotation(exception.getClass(), ResponseStatus.class)) {
            throw exception;
        }
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", "erro.interno", locale);
    }

    private ProblemDetail problema(HttpStatus status, String codigo, String chave, Locale locale, Object... argumentos) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status,
                mensagens.getMessage(chave + ".detalhe", argumentos, locale));
        problema.setTitle(mensagens.getMessage(chave + ".titulo", null, locale));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
