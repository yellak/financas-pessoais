package br.com.financas.backend.usuario;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

class LimiteTentativasFilter extends OncePerRequestFilter {

    private final RequestMatcher login;
    private final RequestMatcher cadastro;
    private final LimiteTentativasAcesso limites;
    private final HandlerExceptionResolver erros;

    LimiteTentativasFilter(RequestMatcher login, RequestMatcher cadastro, LimiteTentativasAcesso limites,
            HandlerExceptionResolver erros) {
        this.login = login;
        this.cadastro = cadastro;
        this.limites = limites;
        this.erros = erros;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requisicao) {
        return !login.matches(requisicao) && !cadastro.matches(requisicao);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        LimiteTentativasAcesso.TentativaLogin tentativa = null;
        try {
            String ip = requisicao.getRemoteAddr();
            if (login.matches(requisicao)) {
                tentativa = limites.iniciarLogin(ip, requisicao.getParameter("email"));
            } else {
                limites.verificarCadastro(ip);
            }
        } catch (LimiteTentativasExcedidoException exception) {
            erros.resolveException(requisicao, resposta, null, exception);
            return;
        }

        try {
            cadeia.doFilter(requisicao, resposta);
        } finally {
            if (tentativa != null) limites.finalizarLogin(tentativa, resposta.getStatus());
        }
    }
}
