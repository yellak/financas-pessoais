package br.com.financas.backend.distribuicao;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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
class DistribuicaoValorIntegrationTest {

    private static final String DISTRIBUICAO = "/api/distribuicao-valor";
    private static final String GASTOS = DISTRIBUICAO + "/gastos";
    private static final String ITEM = GASTOS + "/{id}";
    private static final String ZERAR = DISTRIBUICAO + "/zerar-tudo";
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
    void consultaSalvaConfiguracaoEGerenciaGastosComCalculosExatos() throws Exception {
        var conta = entrar("ana@example.com");
        requisitar(get(DISTRIBUICAO), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDistribuir").value("0.00"))
                .andExpect(jsonPath("$.considerarDizimo").value(false))
                .andExpect(jsonPath("$.dizimo").value("0.00"))
                .andExpect(jsonPath("$.totalGastos").value("0.00"))
                .andExpect(jsonPath("$.restante").value("0.00"))
                .andExpect(jsonPath("$.gastos").isEmpty());
        requisitar(post(ZERAR), conta).andExpect(status().isNoContent());
        assertThat(quantidadeDistribuicoes(conta)).isZero();

        long transporte = criarGasto(conta, "  Transporte  ", "0.10");
        long cursos = criarGasto(conta, "Cursos", "0.20");
        requisitar(get(ITEM, transporte), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Transporte"))
                .andExpect(jsonPath("$.valor").value("0.10"));
        configurar(conta, "1.05", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDistribuir").value("1.05"))
                .andExpect(jsonPath("$.considerarDizimo").value(true))
                .andExpect(jsonPath("$.dizimo").value("0.11"))
                .andExpect(jsonPath("$.totalGastos").value("0.30"))
                .andExpect(jsonPath("$.restante").value("0.64"))
                .andExpect(jsonPath("$.gastos[0].id").value(transporte))
                .andExpect(jsonPath("$.gastos[1].id").value(cursos));
        configurar(conta, "1.05", false).andExpect(status().isOk())
                .andExpect(jsonPath("$.dizimo").value("0.00"))
                .andExpect(jsonPath("$.restante").value("0.75"));
        requisitar(put(ITEM, transporte).contentType(APPLICATION_JSON).content(gasto("Ônibus", "2.10")), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Ônibus"))
                .andExpect(jsonPath("$.valor").value("2.10"));
        requisitar(get(DISTRIBUICAO), conta).andExpect(jsonPath("$.restante").value("-1.25"));
        requisitar(delete(ITEM, cursos), conta).andExpect(status().isNoContent()).andExpect(content().string(""));
        requisitar(get(ITEM, cursos), conta).andExpect(status().isNotFound());
        requisitar(get(DISTRIBUICAO), conta).andExpect(jsonPath("$.gastos.length()").value(1))
                .andExpect(jsonPath("$.totalGastos").value("2.10"));
        assertThat(quantidadeDistribuicoes(conta)).isEqualTo(1);
    }

    @Test
    void protegeAsRotasEZeraSomenteAContaDaSessaoPreservandoOsGastos() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        configurar(ana, "1800", true).andExpect(status().isOk());
        configurar(bia, "100", true).andExpect(status().isOk());
        long moradia = criarGasto(ana, "Moradia", "620");
        long reserva = criarGasto(ana, "Reserva", "0");
        criarGasto(bia, "Cursos", "30.50");

        mvc.perform(get(DISTRIBUICAO)).andExpect(status().isUnauthorized());
        mvc.perform(post(ZERAR)).andExpect(status().isUnauthorized());
        mvc.perform(post(ZERAR).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(get(ITEM, moradia), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("DISTRIBUICAO_GASTO_NAO_ENCONTRADO"));
        requisitar(put(ITEM, moradia).contentType(APPLICATION_JSON).content(gasto("Outro", "2")), bia)
                .andExpect(status().isNotFound());
        requisitar(delete(ITEM, moradia), bia).andExpect(status().isNotFound());

        requisitar(post(ZERAR), ana).andExpect(status().isNoContent()).andExpect(content().string(""));
        requisitar(post(ZERAR), ana).andExpect(status().isNoContent());
        requisitar(get(DISTRIBUICAO), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDistribuir").value("0.00"))
                .andExpect(jsonPath("$.considerarDizimo").value(false))
                .andExpect(jsonPath("$.dizimo").value("0.00"))
                .andExpect(jsonPath("$.totalGastos").value("0.00"))
                .andExpect(jsonPath("$.restante").value("0.00"))
                .andExpect(jsonPath("$.gastos.length()").value(2))
                .andExpect(jsonPath("$.gastos[0].id").value(moradia))
                .andExpect(jsonPath("$.gastos[0].nome").value("Moradia"))
                .andExpect(jsonPath("$.gastos[0].valor").value("0.00"))
                .andExpect(jsonPath("$.gastos[1].id").value(reserva))
                .andExpect(jsonPath("$.gastos[1].nome").value("Reserva"))
                .andExpect(jsonPath("$.gastos[1].valor").value("0.00"));
        requisitar(get(DISTRIBUICAO), bia).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDistribuir").value("100.00"))
                .andExpect(jsonPath("$.considerarDizimo").value(true))
                .andExpect(jsonPath("$.totalGastos").value("30.50"))
                .andExpect(jsonPath("$.restante").value("59.50"));
    }

    @Test
    void rejeitaDadosInvalidosEDescreveOsCamposEmPortugues() throws Exception {
        var conta = entrar("ana@example.com");
        requisitar(put(DISTRIBUICAO).contentType(APPLICATION_JSON).header("Accept-Language", "en-US")
                        .content("{\"valorDistribuir\":\"-0.01\"}"), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros.valorDistribuir").value("O valor deve ser maior ou igual a zero."))
                .andExpect(jsonPath("$.erros.considerarDizimo").value("Informe se o dízimo deve ser considerado."));
        configurar(conta, "0.001", true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.valorDistribuir").exists());
        configurar(conta, "1e+2147483647", false).andExpect(status().isBadRequest());
        configurar(conta, "NaN", true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("REQUISICAO_INVALIDA"));
        requisitar(post(GASTOS).contentType(APPLICATION_JSON).content(gasto("   ", "-1")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.nome").value("Informe o nome do gasto."))
                .andExpect(jsonPath("$.erros.valor").exists());
        requisitar(post(GASTOS).contentType(APPLICATION_JSON).content(gasto("a".repeat(101), "0")), conta)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.nome").exists());
        requisitar(post(GASTOS).contentType(APPLICATION_JSON).content(gasto("a\\u0000b", "1")), conta)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.nome").value("O nome do gasto contém um caractere inválido."));
        assertThat(quantidadeDistribuicoes(conta)).isZero();
    }

    @Test
    void primeiroGastoEPrimeiraConfiguracaoSimultaneosPersistemNaMesmaDistribuicao() throws Exception {
        var conta = entrar("ana@example.com");
        var prontas = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var configuracao = executor.submit(() -> {
                aguardarConcorrencia(prontas);
                configurar(conta, "99999999999999999.99", true).andExpect(status().isOk());
                return null;
            });
            var gasto = executor.submit(() -> {
                aguardarConcorrencia(prontas);
                return criarGasto(conta, "Moradia", "99999999999999999.99");
            });
            configuracao.get(15, TimeUnit.SECONDS);
            gasto.get(15, TimeUnit.SECONDS);
        }
        criarGasto(conta, "Cursos", "0.02");
        assertThat(quantidadeDistribuicoes(conta)).isEqualTo(1);
        requisitar(get(DISTRIBUICAO), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDistribuir").value("99999999999999999.99"))
                .andExpect(jsonPath("$.dizimo").value("10000000000000000.00"))
                .andExpect(jsonPath("$.totalGastos").value("100000000000000000.01"))
                .andExpect(jsonPath("$.restante").value("-10000000000000000.02"));
    }

    @Test
    void bancoGaranteUnicidadeVinculosEValoresValidos() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long id = criarGasto(ana, "Moradia", "1.25");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO distribuicoes_valor (usuario_id) VALUES (?)", ana.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE distribuicao_gastos SET usuario_id = ? WHERE id = ?", bia.id(), id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE distribuicao_gastos SET nome = '   ' WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE distribuicao_gastos SET valor = 'NaN' WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE distribuicoes_valor SET valor_distribuir = -1 WHERE usuario_id = ?",
                ana.id())).isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(quantidadeDistribuicoes(ana)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM distribuicao_gastos WHERE id = ?", Long.class, id)).isZero();
        requisitar(get(DISTRIBUICAO), ana).andExpect(status().isUnauthorized());
    }

    private static void aguardarConcorrencia(CountDownLatch prontas) throws InterruptedException {
        prontas.countDown();
        assertThat(prontas.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private long quantidadeDistribuicoes(Conta conta) {
        return jdbc.queryForObject("SELECT count(*) FROM distribuicoes_valor WHERE usuario_id = ?", Long.class, conta.id());
    }

    private long criarGasto(Conta conta, String nome, String valor) throws Exception {
        var resposta = requisitar(post(GASTOS).contentType(APPLICATION_JSON).content(gasto(nome, valor)), conta)
                .andExpect(status().isCreated()).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo("http://localhost" + GASTOS + "/" + id);
        return id.longValue();
    }

    private ResultActions configurar(Conta conta, String valor, boolean considerarDizimo) throws Exception {
        return requisitar(put(DISTRIBUICAO).contentType(APPLICATION_JSON)
                .content("{\"valorDistribuir\":\"%s\",\"considerarDizimo\":%s}".formatted(valor, considerarDizimo)), conta);
    }

    private static String gasto(String nome, String valor) {
        return "{\"nome\":\"%s\",\"valor\":\"%s\"}".formatted(nome, valor);
    }

    private Conta entrar(String email) throws Exception {
        long id = jdbc.queryForObject("INSERT INTO usuarios (email, senha_hash) VALUES (?, ?) RETURNING id",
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

    private record Conta(long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
