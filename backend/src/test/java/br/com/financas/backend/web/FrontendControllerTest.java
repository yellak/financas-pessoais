package br.com.financas.backend.web;

import br.com.financas.backend.usuario.UsuarioRepository;
import br.com.financas.backend.usuario.UsuarioSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FrontendController.class)
@Import(UsuarioSecurityConfiguration.class)
class FrontendControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UsuarioRepository usuarios;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/index.html", "/dashboard", "/login", "/transacoes/importacao",
            "/orcamentos-mensais/42"})
    void entregaHtmlAtualMesmoSeONavegadorTiverUmaVersaoEmCache(String caminho) throws Exception {
        mvc.perform(get(caminho).accept(MediaType.TEXT_HTML)
                        .header(HttpHeaders.IF_MODIFIED_SINCE, "Wed, 01 Jan 2098 00:00:00 GMT"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.LAST_MODIFIED))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("<div id=\"app\"></div>")));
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
