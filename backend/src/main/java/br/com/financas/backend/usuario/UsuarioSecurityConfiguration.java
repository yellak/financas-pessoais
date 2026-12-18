package br.com.financas.backend.usuario;

import java.time.Clock;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
public class UsuarioSecurityConfiguration {

    @Bean
    UserDetailsService usuariosParaAutenticacao(UsuarioRepository repository) {
        return email -> repository.buscarPorEmail(email.strip()).map(UsuarioAutenticado::new)
                .orElseThrow(() -> new UsernameNotFoundException(null));
    }

    @Bean
    SecurityFilterChain segurancaApi(HttpSecurity http, UsuarioRepository usuarios,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver erros) throws Exception {
        var caminhos = PathPatternRequestMatcher.withDefaults();
        var cadastro = caminhos.matcher(HttpMethod.POST, "/api/usuarios");
        var iniciarSessao = caminhos.matcher(HttpMethod.POST, "/api/sessao");
        var tokenCsrf = caminhos.matcher(HttpMethod.GET, "/api/sessao/csrf");
        var sair = caminhos.matcher(HttpMethod.DELETE, "/api/sessao");
        var sessaoAtual = caminhos.matcher(HttpMethod.GET, "/api/sessao");
        var recursosDaConta = new OrRequestMatcher(caminhos.matcher("/api/categorias/**"),
                caminhos.matcher("/api/transacoes/**"), caminhos.matcher("/api/previsoes-gastos/**"),
                caminhos.matcher("/api/orcamentos-mensais/**"), caminhos.matcher("/api/grupos-orcamentarios/**"),
                caminhos.matcher("/api/capital-reservado/**"), caminhos.matcher("/api/distribuicao-valor/**"));
        var exigeContaAtiva = new OrRequestMatcher(sessaoAtual, recursosDaConta);
        var invalidarSessao = new SecurityContextLogoutHandler();
        AuthenticationEntryPoint autenticacaoObrigatoria = (requisicao, resposta, erro) -> {
            if (erro instanceof CredentialsExpiredException) {
                invalidarSessao.logout(requisicao, resposta, SecurityContextHolder.getContext().getAuthentication());
            }
            responderErro(erros, requisicao, resposta, HttpStatus.UNAUTHORIZED, erro);
        };

        var limites = new LimiteTentativasAcesso(Clock.systemUTC());
        return http.securityMatcher(caminhos.matcher("/api/**"))
                .authorizeHttpRequests(acesso -> acesso.requestMatchers(cadastro, iniciarSessao, tokenCsrf).permitAll()
                        .requestMatchers(exigeContaAtiva).access((autenticacao, contexto) -> {
                            if (!(autenticacao.get().getPrincipal() instanceof UsuarioAutenticado usuario)) {
                                return new AuthorizationDecision(false);
                            }
                            if (!usuarios.existsByIdAndAtivoTrue(usuario.id())) {
                                throw new CredentialsExpiredException(null);
                            }
                            return new AuthorizationDecision(true);
                        }).anyRequest().denyAll())
                .httpBasic(AbstractHttpConfigurer::disable)
                .csrf(csrf -> csrf.ignoringRequestMatchers(cadastro))
                .addFilterAfter(new LimiteTentativasFilter(iniciarSessao, cadastro, limites, erros), CsrfFilter.class)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(login -> login.loginPage("/login").loginProcessingUrl("/api/sessao")
                        .usernameParameter("email").passwordParameter("senha")
                        .successHandler((requisicao, resposta, autenticacao) ->
                                resposta.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler(autenticacaoObrigatoria::commence))
                .logout(logout -> logout.logoutRequestMatcher(sair).deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(excecoes -> excecoes.authenticationEntryPoint((requisicao, resposta, erro) -> {
                            if (exigeContaAtiva.matches(requisicao)) {
                                autenticacaoObrigatoria.commence(requisicao, resposta, erro);
                            } else {
                                responderErro(erros, requisicao, resposta, HttpStatus.FORBIDDEN, new AccessDeniedException(null));
                            }
                        })
                        .accessDeniedHandler((requisicao, resposta, erro) -> {
                            var autenticacao = SecurityContextHolder.getContext().getAuthentication();
                            if (exigeContaAtiva.matches(requisicao)
                                    && (autenticacao == null || !(autenticacao.getPrincipal() instanceof UsuarioAutenticado))) {
                                autenticacaoObrigatoria.commence(requisicao, resposta, new InsufficientAuthenticationException(null));
                            } else {
                                responderErro(erros, requisicao, resposta, HttpStatus.FORBIDDEN, erro);
                            }
                        }))
                .build();
    }

    private void responderErro(HandlerExceptionResolver erros, HttpServletRequest requisicao,
            HttpServletResponse resposta, HttpStatus status, Exception erro) {
        resposta.setStatus(status.value());
        erros.resolveException(requisicao, resposta, null, erro);
    }
}
