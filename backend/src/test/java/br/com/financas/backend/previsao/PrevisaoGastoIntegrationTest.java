package br.com.financas.backend.previsao;

import java.math.BigDecimal;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PrevisaoGastoIntegrationTest {

    private static final String LISTA = "/api/previsoes-gastos";
    private static final String ITEM = LISTA + "/{id}";
    private static final String ZERAR = LISTA + "/zerar-valores";
    private static final String SENHA = "credencial temporária de teste";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.config.import", () -> "");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder senhas;

    @BeforeEach
    void limpar() {
        jdbc.update("DELETE FROM usuarios");
    }

    @Test
    void criaEditaEExcluiComTotaisExatosPorCategoria() throws Exception {
        var conta = entrar("ana@example.com");
        long transporte = categoria(conta, "Transporte");
        long mercado = categoria(conta, "Mercado");
        requisitar(get(LISTA), conta).andExpect(status().isOk()).andExpect(jsonPath("$.itens").isEmpty())
                .andExpect(jsonPath("$.totalEstimado").value("0.00")).andExpect(jsonPath("$.totaisPorCategoria").isEmpty());
        requisitar(post(ZERAR), conta).andExpect(status().isNoContent());

        long uber = criar(conta, transporte, "  Uber  ", "12.10");
        long gasolina = criar(conta, transporte, "Gasolina", "20.20");
        long compra = criar(conta, mercado, "Compra", "8");

        requisitar(get(ITEM, uber), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Uber")).andExpect(jsonPath("$.valorEstimado").value("12.10"));
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].id").value(uber))
                .andExpect(jsonPath("$.itens[1].id").value(gasolina))
                .andExpect(jsonPath("$.itens[2].id").value(compra))
                .andExpect(jsonPath("$.itens[2].categoriaNome").value("Mercado"))
                .andExpect(jsonPath("$.totalEstimado").value("40.30"))
                .andExpect(jsonPath("$.totaisPorCategoria[0].categoriaId").value(transporte))
                .andExpect(jsonPath("$.totaisPorCategoria[0].totalEstimado").value("32.30"))
                .andExpect(jsonPath("$.totaisPorCategoria[1].nome").value("Mercado"))
                .andExpect(jsonPath("$.totaisPorCategoria[1].totalEstimado").value("8.00"));

        requisitar(put(ITEM, uber).contentType(APPLICATION_JSON).content(json(mercado, "Entrega", "3.30")), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaId").value(mercado))
                .andExpect(jsonPath("$.categoriaNome").value("Mercado"));
        requisitar(delete(ITEM, gasolina), conta).andExpect(status().isNoContent()).andExpect(content().string(""));
        requisitar(get(ITEM, gasolina), conta).andExpect(status().isNotFound());
        requisitar(get(LISTA), conta).andExpect(status().isOk()).andExpect(jsonPath("$.totalEstimado").value("11.30"))
                .andExpect(jsonPath("$.totaisPorCategoria.length()").value(1))
                .andExpect(jsonPath("$.totaisPorCategoria[0].totalEstimado").value("11.30"));
    }

    @Test
    void protegeEscritasEConsultasEzeraApenasAsPrevisoesDaConta() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long transporte = categoria(ana, "Transporte");
        long categoriaBia = categoria(bia, "Mercado");
        long compra = criar(ana, mercado, "Compra", "8.15");
        long gasolina = criar(ana, transporte, "Gasolina", "12.00");
        criar(bia, categoriaBia, "Almoço", "30.50");
        jdbc.update("INSERT INTO transacoes (usuario_id, categoria_id, data, descricao, valor) VALUES (?, ?, CURRENT_DATE, ?, ?)",
                ana.id(), mercado, "Uma transação", new BigDecimal("-9.00"));

        mvc.perform(get(LISTA)).andExpect(status().isUnauthorized());
        mvc.perform(post(ZERAR)).andExpect(status().isUnauthorized());
        mvc.perform(post(ZERAR).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(get(ITEM, compra), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("PREVISAO_GASTO_NAO_ENCONTRADA"));
        requisitar(put(ITEM, compra).contentType(APPLICATION_JSON).content(json(categoriaBia, "Almoço", "2")), bia)
                .andExpect(status().isNotFound());
        requisitar(delete(ITEM, compra), bia).andExpect(status().isNotFound());
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(categoriaBia, "Compra", "10")), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));
        requisitar(put(ITEM, compra).contentType(APPLICATION_JSON).content(json(categoriaBia, "Compra", "10")), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));

        requisitar(post(ZERAR), ana).andExpect(status().isNoContent()).andExpect(content().string(""));
        requisitar(post(ZERAR), ana).andExpect(status().isNoContent());
        requisitar(get(LISTA), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(2)).andExpect(jsonPath("$.itens[0].id").value(compra))
                .andExpect(jsonPath("$.itens[0].descricao").value("Compra"))
                .andExpect(jsonPath("$.itens[0].categoriaId").value(mercado))
                .andExpect(jsonPath("$.itens[0].valorEstimado").value("0.00"))
                .andExpect(jsonPath("$.itens[1].id").value(gasolina))
                .andExpect(jsonPath("$.itens[1].valorEstimado").value("0.00"))
                .andExpect(jsonPath("$.totalEstimado").value("0.00"))
                .andExpect(jsonPath("$.totaisPorCategoria[0].categoriaId").value(mercado))
                .andExpect(jsonPath("$.totaisPorCategoria[0].totalEstimado").value("0.00"))
                .andExpect(jsonPath("$.totaisPorCategoria[1].categoriaId").value(transporte))
                .andExpect(jsonPath("$.totaisPorCategoria[1].totalEstimado").value("0.00"));
        requisitar(get(LISTA), bia).andExpect(status().isOk()).andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.totalEstimado").value("30.50"));
        assertThat(jdbc.queryForObject("SELECT valor FROM transacoes WHERE usuario_id = ?", BigDecimal.class, ana.id()))
                .isEqualByComparingTo("-9.00");
    }

    @Test
    void validaDescricaoCategoriaEValorSemArredondar() throws Exception {
        var conta = entrar("ana@example.com");
        long categoria = categoria(conta, "Mercado");
        requisitar(post(LISTA).contentType(APPLICATION_JSON).header("Accept-Language", "en-US")
                        .content(json(0, "   ", "-1.00")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros.descricao").value("A descrição é obrigatória."))
                .andExpect(jsonPath("$.erros.categoriaId").value("Informe um identificador de categoria positivo."))
                .andExpect(jsonPath("$.erros.valorEstimado").value("O valor estimado deve ser maior ou igual a zero."));
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(categoria, "Compra", "1.001")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valorEstimado").exists());
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(categoria, "Compra", "100000000000000000")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valorEstimado").exists());
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(categoria, "Compra", "NaN")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("REQUISICAO_INVALIDA"));
        criar(conta, categoria, "Sem valor agora", "0");
        criar(conta, categoria, "Valor máximo", "99999999999999999.99");
        criar(conta, categoria, "Diferença", "0.01");
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].valorEstimado").value("0.00"))
                .andExpect(jsonPath("$.totalEstimado").value("100000000000000000.00"));
    }

    @Test
    void bancoImpedeVinculosInvalidosEPreservaACascataDaConta() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long id = criar(ana, mercado, "Compra", "10.00");

        assertThatThrownBy(() -> jdbc.update("UPDATE previsoes_gastos SET usuario_id = ? WHERE id = ?", bia.id(), id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE previsoes_gastos SET valor_estimado = 'NaN' WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE previsoes_gastos SET descricao = ? WHERE id = ?", " \t\n", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        requisitar(delete("/api/categorias/{id}", mercado), ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_EM_USO"));

        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM previsoes_gastos WHERE id = ?", Long.class, id)).isZero();
        requisitar(get(LISTA), ana).andExpect(status().isUnauthorized());
        assertThat(ana.sessao().isInvalid()).isTrue();
    }

    private Conta entrar(String email) throws Exception {
        Long id = jdbc.queryForObject("INSERT INTO usuarios (email, senha_hash) VALUES (?, ?) RETURNING id",
                Long.class, email, senhas.encode(SENHA));
        var sessao = new MockHttpSession();
        var csrf = csrf(sessao);
        mvc.perform(post("/api/sessao").session(sessao).header(csrf.cabecalho(), csrf.token())
                        .contentType(APPLICATION_FORM_URLENCODED).param("email", email).param("senha", SENHA))
                .andExpect(status().isNoContent());
        return new Conta(id, sessao, csrf(sessao));
    }

    private Csrf csrf(MockHttpSession sessao) throws Exception {
        String resposta = mvc.perform(get("/api/sessao/csrf").session(sessao)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Csrf(JsonPath.read(resposta, "$.headerName"), JsonPath.read(resposta, "$.token"));
    }

    private long categoria(Conta conta, String nome) {
        return jdbc.queryForObject("INSERT INTO categorias (usuario_id, nome) VALUES (?, ?) RETURNING id",
                Long.class, conta.id(), nome);
    }

    private long criar(Conta conta, long categoria, String descricao, String valor) throws Exception {
        var resposta = requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(categoria, descricao, valor)), conta)
                .andExpect(status().isCreated()).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo("http://localhost" + LISTA + "/" + id);
        return id.longValue();
    }

    private static String json(long categoria, String descricao, String valor) {
        return """
                {"categoriaId":%d,"descricao":"%s","valorEstimado":"%s"}
                """.formatted(categoria, descricao, valor);
    }

    private ResultActions requisitar(MockHttpServletRequestBuilder requisicao, Conta conta) throws Exception {
        return mvc.perform(requisicao.session(conta.sessao()).header(conta.csrf().cabecalho(), conta.csrf().token()));
    }

    private record Conta(Long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
