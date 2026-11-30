package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.com.financas.backend.common.IdiomaConfiguration;
import br.com.financas.backend.usuario.UsuarioAutenticado;
import br.com.financas.backend.usuario.UsuarioRepository;
import br.com.financas.backend.usuario.UsuarioSecurityConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransacaoController.class)
@Import({IdiomaConfiguration.class, UsuarioSecurityConfiguration.class})
class TransacaoControllerTest {

    private static final String EXTRATO = "/api/transacoes";
    private static final long USUARIO_ID = 7L;
    private static final String JSON = """
            {"data":"2026-11-30","categoriaId":2,"descricao":"  Mercado  ","valor":-10.50,"usuarioId":99,"id":99}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TransacaoService service;

    @MockitoBean
    private UsuarioRepository usuarios;

    private UsuarioAutenticado usuario;

    @BeforeEach
    void autenticar() {
        usuario = mock(UsuarioAutenticado.class);
        when(usuario.id()).thenReturn(USUARIO_ID);
        when(usuarios.existsById(USUARIO_ID)).thenReturn(true);
    }

    @Test
    void protegeAsRotasComSessaoECsrf() throws Exception {
        mvc.perform(get(EXTRATO)).andExpect(status().isUnauthorized());
        mvc.perform(post(EXTRATO).contentType(APPLICATION_JSON).content(JSON)).andExpect(status().isUnauthorized());
        mvc.perform(post(EXTRATO).with(user(usuario)).contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void usaContaDaSessaoEConverteDataEValor() throws Exception {
        var data = LocalDate.of(2026, 11, 30);
        var valor = new BigDecimal("-10.50");
        var entrada = new TransacaoRequest(data, 2L, "Mercado", valor);
        when(service.criar(USUARIO_ID, entrada))
                .thenReturn(new TransacaoResponse(1L, USUARIO_ID, data, 2L, "Mercado", valor));

        mvc.perform(post(EXTRATO).with(user(usuario)).with(csrf().asHeader()).contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/transacoes/1"))
                .andExpect(jsonPath("$.data").value("2026-11-30"))
                .andExpect(jsonPath("$.valor").value(-10.50))
                .andExpect(jsonPath("$.usuarioId").value(7));
        verify(service).criar(USUARIO_ID, entrada);
    }

    @Test
    void aplicaPaginacaoPadraoEValidaParametros() throws Exception {
        var padrao = new FiltroTransacoes(null, null, null, null, null, null, null, 0, 20, null, null);
        when(service.listar(USUARIO_ID, padrao)).thenReturn(new PaginaTransacoesResponse(List.of(), 0, 20, 0, 0));
        mvc.perform(get(EXTRATO).with(user(usuario)).param("usuarioId", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamanho").value(20));
        verify(service).listar(USUARIO_ID, padrao);

        mvc.perform(get(EXTRATO).with(user(usuario)).param("pagina", "-1").param("tamanho", "101")
                        .param("dataInicio", "2026-11-30").param("dataFim", "2026-11-01")
                        .param("operadorValor", "ENTRE").param("valor", "4").param("valorFinal", "2"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros.pagina").exists()).andExpect(jsonPath("$.erros.tamanho").exists())
                .andExpect(jsonPath("$.erros.periodoValido").exists()).andExpect(jsonPath("$.erros.filtroValorValido").exists());
        mvc.perform(get(EXTRATO).with(user(usuario)).param("dataInicio", "data inválida").param("operadorValor", "inválido"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.dataInicio").value("Informe um valor no formato válido para este campo."))
                .andExpect(jsonPath("$.erros.operadorValor").exists());
        mvc.perform(get(EXTRATO).with(user(usuario)).param("ordenarPor", "CATEGORIA_ID").param("direcao", "LATERAL"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.ordenarPor").exists())
                .andExpect(jsonPath("$.erros.direcao").exists());
    }

    @Test
    void rejeitaHorarioNoCorpoEValorZeroOuForaDaPrecisao() throws Exception {
        mvc.perform(post(EXTRATO).with(user(usuario)).with(csrf()).contentType(APPLICATION_JSON)
                        .content(JSON.replace("2026-11-30", "2026-11-30T12:00:00")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("REQUISICAO_INVALIDA"));
        mvc.perform(post(EXTRATO).with(user(usuario)).with(csrf()).contentType(APPLICATION_JSON)
                        .content(JSON.replace("-10.50", "0")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valorDiferenteDeZero").exists());
        mvc.perform(post(EXTRATO).with(user(usuario)).with(csrf()).contentType(APPLICATION_JSON)
                        .content(JSON.replace("-10.50", "-10.501")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valor").exists());
        verifyNoInteractions(service);
    }
}
