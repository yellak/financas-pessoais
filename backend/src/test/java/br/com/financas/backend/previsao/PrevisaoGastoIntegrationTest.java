package br.com.financas.backend.previsao;

import java.math.BigDecimal;

import com.jayway.jsonpath.JsonPath;
import org.flywaydb.core.Flyway;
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

    @Test
    void somaCategoriasEGruposSeparadamenteEPermiteTrocarAClassificacao() throws Exception {
        var conta = entrar("ana@example.com");
        long categoria = categoria(conta, "Mercado");
        long grupo = grupo(conta, "Essenciais");
        jdbc.update("INSERT INTO grupo_orcamentario_categorias (usuario_id, grupo_id, categoria_id) VALUES (?, ?, ?)",
                conta.id(), grupo, categoria);
        long compra = criar(conta, categoria, "Compra", "10.25");
        var resposta = requisitar(post(LISTA).contentType(APPLICATION_JSON).content(jsonGrupo(grupo, "Semana", "20.10")), conta)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.grupoOrcamentarioId").value(grupo))
                .andExpect(jsonPath("$.grupoOrcamentarioNome").value("Essenciais"))
                .andExpect(jsonPath("$.categoriaId").doesNotExist()).andReturn().getResponse();
        long semana = ((Number) JsonPath.read(resposta.getContentAsString(), "$.id")).longValue();

        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.totalEstimado").value("30.35"))
                .andExpect(jsonPath("$.totaisPorCategoria[0].totalEstimado").value("10.25"))
                .andExpect(jsonPath("$.totaisPorGrupoOrcamentario[0].grupoOrcamentarioId").value(grupo))
                .andExpect(jsonPath("$.totaisPorGrupoOrcamentario[0].totalEstimado").value("20.10"));

        requisitar(put(ITEM, compra).contentType(APPLICATION_JSON).content(jsonGrupo(grupo, "Compra", "10.25")), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaId").doesNotExist());
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.totaisPorCategoria").isEmpty())
                .andExpect(jsonPath("$.totaisPorGrupoOrcamentario[0].totalEstimado").value("30.35"));
        requisitar(put(ITEM, semana).contentType(APPLICATION_JSON).content(json(categoria, "Semana", "20.10")), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.grupoOrcamentarioId").doesNotExist());

        requisitar(post(ZERAR), conta).andExpect(status().isNoContent());
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEstimado").value("0.00"))
                .andExpect(jsonPath("$.totaisPorCategoria[0].totalEstimado").value("0.00"))
                .andExpect(jsonPath("$.totaisPorGrupoOrcamentario[0].totalEstimado").value("0.00"));

        requisitar(delete("/api/grupos-orcamentarios/{id}", grupo), conta).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_EM_USO"));
        requisitar(get("/api/grupos-orcamentarios/{id}", grupo), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias[0].id").value(categoria));
        jdbc.update("DELETE FROM usuarios WHERE id = ?", conta.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM previsoes_gastos WHERE usuario_id = ?", Long.class, conta.id()))
                .isZero();
    }

    @Test
    void exigeUmUnicoVinculoDaPropriaContaNaApiENoBanco() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long categoria = categoria(ana, "Mercado");
        long grupo = grupo(ana, "Essenciais");
        long grupoBia = grupo(bia, "Essenciais");
        long previsao = criar(ana, categoria, "Compra", "10");

        requisitar(post(LISTA).contentType(APPLICATION_JSON).content("""
                {"descricao":"Compra","valorEstimado":"10.00"}
                """), ana).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.classificacaoValida").exists());
        requisitar(put(ITEM, previsao).contentType(APPLICATION_JSON).content("""
                {"categoriaId":%d,"grupoOrcamentarioId":%d,"descricao":"Compra","valorEstimado":"10.00"}
                """.formatted(categoria, grupo)), ana).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.classificacaoValida").exists());
        requisitar(put(ITEM, previsao).contentType(APPLICATION_JSON).content(jsonGrupo(grupoBia, "Compra", "10")), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_NAO_ENCONTRADO"));
        assertThatThrownBy(() -> jdbc.update("UPDATE previsoes_gastos SET categoria_id = NULL WHERE id = ?", previsao))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE previsoes_gastos SET grupo_orcamentario_id = ? WHERE id = ?",
                grupo, previsao)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE previsoes_gastos SET categoria_id = NULL, grupo_orcamentario_id = ? WHERE id = ?
                """, grupoBia, previsao)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void migraPrevisaoLegadaPreservandoValorECategoria() {
        var flyway = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("teste_migracao_previsoes");
        flyway.target("9").load().migrate();
        jdbc.update("INSERT INTO teste_migracao_previsoes.usuarios (id, email, senha_hash) VALUES (?, ?, ?)",
                1L, "ana@example.com", senhas.encode(SENHA));
        jdbc.update("INSERT INTO teste_migracao_previsoes.categorias (id, usuario_id, nome) VALUES (?, ?, ?)",
                2L, 1L, "Mercado");
        jdbc.update("""
                INSERT INTO teste_migracao_previsoes.previsoes_gastos
                    (id, usuario_id, categoria_id, descricao, valor_estimado)
                VALUES (3, 1, 2, 'Compra', 45.60)
                """);

        flyway.target("latest").load().migrate();

        assertThat(jdbc.queryForMap("SELECT * FROM teste_migracao_previsoes.previsoes_gastos WHERE id = 3"))
                .containsEntry("categoria_id", 2L).containsEntry("usuario_id", 1L)
                .containsEntry("descricao", "Compra").containsEntry("valor_estimado", new BigDecimal("45.60"))
                .containsEntry("grupo_orcamentario_id", null);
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

    private long grupo(Conta conta, String nome) {
        return jdbc.queryForObject("INSERT INTO grupos_orcamentarios (usuario_id, nome) VALUES (?, ?) RETURNING id",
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

    private static String jsonGrupo(long grupo, String descricao, String valor) {
        return """
                {"grupoOrcamentarioId":%d,"descricao":"%s","valorEstimado":"%s"}
                """.formatted(grupo, descricao, valor);
    }

    private ResultActions requisitar(MockHttpServletRequestBuilder requisicao, Conta conta) throws Exception {
        return mvc.perform(requisicao.session(conta.sessao()).header(conta.csrf().cabecalho(), conta.csrf().token()));
    }

    private record Conta(Long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
