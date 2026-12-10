package br.com.financas.backend.grupo;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class GrupoOrcamentarioIntegrationTest {

    private static final String LISTA = "/api/grupos-orcamentarios";
    private static final String ITEM = LISTA + "/{id}";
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
    void cadastraGrupoCompartilhaCategoriasETrocaVinculosSemApagarCategorias() throws Exception {
        var conta = entrar("ana@example.com");
        long mercado = categoria(conta, "Mercado", true);
        long transporte = categoria(conta, "Transporte", false);
        long essenciais = criar(conta, "  Essenciais  ", mercado + "," + transporte);
        long semana = criar(conta, "Semana", Long.toString(mercado));
        long vazio = criar(conta, "Vazio", "");

        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Essenciais"))
                .andExpect(jsonPath("$[0].categorias.length()").value(2))
                .andExpect(jsonPath("$[0].categorias[0].id").value(mercado))
                .andExpect(jsonPath("$[0].categorias[1].ativa").value(false))
                .andExpect(jsonPath("$[1].categorias[0].id").value(mercado))
                .andExpect(jsonPath("$[2].id").value(vazio))
                .andExpect(jsonPath("$[2].categorias").isEmpty());
        requisitar(put(ITEM, essenciais).contentType(APPLICATION_JSON)
                .content(json("Essenciais", Long.toString(transporte))), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.categorias.length()").value(1));
        requisitar(get(ITEM, essenciais), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias[0].id").value(transporte));
        requisitar(delete(ITEM, essenciais), conta).andExpect(status().isNoContent());
        requisitar(get(ITEM, essenciais), conta).andExpect(status().isNotFound());
        requisitar(get("/api/categorias/{id}", transporte), conta).andExpect(status().isOk());

        requisitar(delete("/api/categorias/{id}", mercado), conta).andExpect(status().isNoContent());
        requisitar(get(ITEM, semana), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias").isEmpty());
    }

    @Test
    void protegeOsGruposEAsCategoriasDaContaNaApiENoBanco() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado", true);
        long casa = categoria(bia, "Casa", true);
        long grupo = criar(ana, "Essenciais", Long.toString(mercado));
        long grupoBia = criar(bia, "essenciais", Long.toString(casa));

        mvc.perform(get(LISTA)).andExpect(status().isUnauthorized());
        mvc.perform(post(LISTA).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(get(LISTA), bia).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(grupoBia));
        requisitar(get(ITEM, grupo), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_NAO_ENCONTRADO"));
        requisitar(put(ITEM, grupo).contentType(APPLICATION_JSON).content(json("Outro", "")), bia)
                .andExpect(status().isNotFound());
        requisitar(delete(ITEM, grupo), bia).andExpect(status().isNotFound());
        requisitar(put(ITEM, grupo).contentType(APPLICATION_JSON).content(json("Novo", Long.toString(casa))), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));
        requisitar(get(ITEM, grupo), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Essenciais"))
                .andExpect(jsonPath("$.categorias[0].id").value(mercado));

        String vincular = "INSERT INTO grupo_orcamentario_categorias VALUES (?, ?, ?)";
        assertThatThrownBy(() -> jdbc.update(vincular, ana.id(), grupo, casa))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(vincular, bia.id(), grupo, casa))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM grupos_orcamentarios WHERE id = ?", Long.class, grupo))
                .isZero();
        requisitar(get(ITEM, grupoBia), bia).andExpect(status().isOk());
    }

    @Test
    void validaOsCamposERejeitaNomesRepetidosNaConta() throws Exception {
        var conta = entrar("ana@example.com");
        long categoria = categoria(conta, "Mercado", true);

        requisitar(post(LISTA).contentType(APPLICATION_JSON).content("{\"nome\":\"   \"}"), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros.nome").value("O nome do grupo é obrigatório."))
                .andExpect(jsonPath("$.erros.categoriaIds").exists());
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json("Grupo", categoria + "," + categoria)), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.categoriaIds").exists());
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json("Grupo", "null,0")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"));
        criar(conta, "Essenciais", "");
        requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json("essenciais", "")), conta)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_NOME_DUPLICADO"));
    }

    private long criar(Conta conta, String nome, String ids) throws Exception {
        var resposta = requisitar(post(LISTA).contentType(APPLICATION_JSON).content(json(nome, ids)), conta)
                .andExpect(status().isCreated()).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo("http://localhost" + LISTA + "/" + id);
        return id.longValue();
    }

    private static String json(String nome, String ids) {
        return """
                {"nome":"%s","categoriaIds":[%s]}
                """.formatted(nome, ids);
    }

    private long categoria(Conta conta, String nome, boolean ativa) {
        return jdbc.queryForObject("INSERT INTO categorias (usuario_id, nome, ativa) VALUES (?, ?, ?) RETURNING id",
                Long.class, conta.id(), nome, ativa);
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

    private ResultActions requisitar(MockHttpServletRequestBuilder requisicao, Conta conta) throws Exception {
        return mvc.perform(requisicao.session(conta.sessao()).header(conta.csrf().cabecalho(), conta.csrf().token()));
    }

    private record Conta(Long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
