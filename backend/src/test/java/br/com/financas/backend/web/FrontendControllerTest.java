package br.com.financas.backend.web;

import br.com.financas.backend.usuario.UsuarioRepository;
import br.com.financas.backend.usuario.UsuarioSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FrontendController.class)
@Import(UsuarioSecurityConfiguration.class)
class FrontendControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UsuarioRepository usuarios;

    @ParameterizedTest
    @ValueSource(strings = {"/login", "/transacoes/importacao", "/orcamentos-mensais/42"})
    void encaminhaRotasDaInterfaceParaOVue(String caminho) throws Exception {
        mvc.perform(get(caminho).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/assets/ausente.js", "/pagina-inexistente"})
    void retorna404ParaRecursosAusentesMesmoComAcceptHtml(String caminho) throws Exception {
        mvc.perform(get(caminho).accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotFound());
    }

    @Test
    void mantemAutenticacaoDaApiAoNavegarDiretamente() throws Exception {
        mvc.perform(get("/api/transacoes").accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized());
    }
}
