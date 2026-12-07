package br.com.financas.backend.capitalreservado;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CapitalReservadoIntegrationTest {

    private static final String BASE = "/api/capital-reservado";
    private static final String PROPOSITOS = BASE + "/propositos";
    private static final String RESERVAS = BASE + "/reservas";
    private static final String RESUMO = BASE + "/resumo";
    private static final String VALOR_ESPERADO = BASE + "/valor-esperado";
    private static final String APLICAR = RESERVAS + "/aplicar";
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
    void somaValoresComSinalPorLocalEAplicaSobreSaldoExistente() throws Exception {
        var conta = entrar("ana@example.com");
        requisitar(get(RESUMO), conta)
                .andExpect(jsonPath("$.propositos.totaisPorLocal.RENDA_FIXA").value("0.00"))
                .andExpect(jsonPath("$.reservasPendentes.totaisPorLocal.POUPANCA").value("0.00"))
                .andExpect(jsonPath("$.valorEsperado").value("0.00"))
                .andExpect(jsonPath("$.valorEsperadoAtingido").value(true));

        long viagem = criar(conta, PROPOSITOS, """
                {"nome":"  Viagem  ","valorEstimado":2000,"localReserva":"RENDA_FIXA"}
                """);
        long compras = criar(conta, PROPOSITOS, """
                {"nome":"Compras","localReserva":"POUPANCA"}
                """);
        requisitar(get(PROPOSITOS), conta)
                .andExpect(jsonPath("$[0].nome").value("Viagem"))
                .andExpect(jsonPath("$[0].valorEstimado").value("2000.00"))
                .andExpect(jsonPath("$[1].valorEstimado").doesNotExist())
                .andExpect(jsonPath("$[1].valorReservado").value("0.00"));
        criarReserva(conta, viagem, "40.10");
        requisitar(post(APLICAR), conta).andExpect(status().isNoContent());

        criarReserva(conta, viagem, "12.10");
        criarReserva(conta, viagem, "-2.05");
        criarReserva(conta, compras, "-3.02");
        requisitar(get(RESUMO), conta)
                .andExpect(jsonPath("$.propositos.totalReservado").value("40.10"))
                .andExpect(jsonPath("$.propositos.totaisPorLocal.RENDA_FIXA").value("40.10"))
                .andExpect(jsonPath("$.reservasPendentes.totalReservado").value("7.03"))
                .andExpect(jsonPath("$.reservasPendentes.totaisPorLocal.RENDA_FIXA").value("10.05"))
                .andExpect(jsonPath("$.reservasPendentes.totaisPorLocal.POUPANCA").value("-3.02"))
                .andExpect(jsonPath("$.valorEsperadoAtingido").value(false));
        requisitar(put(VALOR_ESPERADO).contentType(APPLICATION_JSON).content("""
                {"valorEsperado":"7.03"}
                """), conta).andExpect(status().isNoContent());
        requisitar(get(RESUMO), conta).andExpect(jsonPath("$.valorEsperadoAtingido").value(true));

        requisitar(post(APLICAR), conta).andExpect(status().isNoContent());
        requisitar(post(APLICAR), conta).andExpect(status().isNoContent());
        requisitar(get(RESERVAS), conta).andExpect(jsonPath("$").isEmpty());
        requisitar(get(PROPOSITOS + "/{id}", viagem), conta).andExpect(jsonPath("$.valorReservado").value("50.15"));
        requisitar(get(PROPOSITOS + "/{id}", compras), conta).andExpect(jsonPath("$.valorReservado").value("-3.02"));
        requisitar(get(RESUMO), conta)
                .andExpect(jsonPath("$.propositos.totalReservado").value("47.13"))
                .andExpect(jsonPath("$.reservasPendentes.totalReservado").value("0.00"))
                .andExpect(jsonPath("$.valorEsperado").value("0.00"))
                .andExpect(jsonPath("$.valorEsperadoAtingido").value(true));

        requisitar(put(VALOR_ESPERADO).contentType(APPLICATION_JSON).content("""
                {"valorEsperado":"15.00"}
                """), conta).andExpect(status().isNoContent());
        requisitar(post(APLICAR), conta).andExpect(status().isNoContent());
        requisitar(get(RESUMO), conta).andExpect(jsonPath("$.valorEsperado").value("15.00"));
    }

    @Test
    void protegeSaldoInicialNaEdicaoEExigeRetiradaAntesDaExclusao() throws Exception {
        var conta = entrar("ana@example.com");
        long viagem = criar(conta, PROPOSITOS, """
                {"nome":"Viagem","localReserva":"RENDA_FIXA","valorReservado":"20.05"}
                """);
        requisitar(put(PROPOSITOS + "/{id}", viagem).contentType(APPLICATION_JSON)
                .content("""
                        {"nome":"Viagem","localReserva":"POUPANCA","valorReservado":"0.00"}
                        """), conta).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.valorReservado")
                        .value("O valor reservado só pode ser informado no cadastro do propósito."));
        requisitar(delete(PROPOSITOS + "/{id}", viagem), conta).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAPITAL_RESERVADO_PROPOSITO_COM_SALDO_POSITIVO"));
        requisitar(put(PROPOSITOS + "/{id}", viagem).contentType(APPLICATION_JSON)
                .content(proposito("Viagem", "POUPANCA")), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorReservado").value("20.05"));
        long retirada = criarReserva(conta, viagem, "-20.05");
        requisitar(get(BASE), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.propositos[0].valorReservado").value("20.05"))
                .andExpect(jsonPath("$.reservasPendentes[0].id").value(retirada))
                .andExpect(jsonPath("$.resumo.propositos.totaisPorLocal.POUPANCA").value("20.05"))
                .andExpect(jsonPath("$.resumo.reservasPendentes.totalReservado").value("-20.05"));
        requisitar(post(APLICAR), conta).andExpect(status().isNoContent());
        requisitar(delete(PROPOSITOS + "/{id}", viagem), conta).andExpect(status().isNoContent());
    }

    @Test
    void editaPropositosEReservasEProtegeLancamentosPendentes() throws Exception {
        var conta = entrar("ana@example.com");
        long viagem = criar(conta, PROPOSITOS, proposito("Viagem", "RENDA_FIXA"));
        long compras = criar(conta, PROPOSITOS, proposito("Compras", "POUPANCA"));
        long reserva = criarReserva(conta, viagem, "10.01");
        requisitar(delete(PROPOSITOS + "/{id}", viagem), conta).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAPITAL_RESERVADO_PROPOSITO_COM_RESERVAS_PENDENTES"));
        requisitar(put(PROPOSITOS + "/{id}", viagem).contentType(APPLICATION_JSON)
                .content(proposito("Viagem em família", "POUPANCA")), conta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Viagem em família"));
        requisitar(get(RESUMO), conta)
                .andExpect(jsonPath("$.reservasPendentes.totaisPorLocal.POUPANCA").value("10.01"));

        requisitar(put(RESERVAS + "/{id}", reserva).contentType(APPLICATION_JSON)
                .content(reserva(compras, "-0.01")), conta).andExpect(status().isOk());
        requisitar(get(RESERVAS + "/{id}", reserva), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.propositoId").value(compras))
                .andExpect(jsonPath("$.valorReservado").value("-0.01"));
        requisitar(delete(PROPOSITOS + "/{id}", viagem), conta).andExpect(status().isNoContent());
        requisitar(delete(RESERVAS + "/{id}", reserva), conta).andExpect(status().isNoContent());
        requisitar(get(RESERVAS + "/{id}", reserva), conta).andExpect(status().isNotFound());
        requisitar(delete(PROPOSITOS + "/{id}", compras), conta).andExpect(status().isNoContent());
    }

    @Test
    void validaDadosEIsolaContasNaApiENoBanco() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long viagem = criar(ana, PROPOSITOS, proposito("Viagem", "RENDA_FIXA"));
        long reservaAna = criarReserva(ana, viagem, "20.00");
        long casa = criar(bia, PROPOSITOS, proposito("Casa", "POUPANCA"));
        criarReserva(bia, casa, "10.10");
        requisitar(put(VALOR_ESPERADO).contentType(APPLICATION_JSON).content("""
                {"valorEsperado":-4.10}
                """), ana).andExpect(status().isNoContent());

        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(get(RESUMO)).andExpect(status().isUnauthorized());
        mvc.perform(post(APLICAR).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(get(PROPOSITOS + "/{id}", viagem), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CAPITAL_RESERVADO_PROPOSITO_NAO_ENCONTRADO"));
        requisitar(get(RESERVAS + "/{id}", reservaAna), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CAPITAL_RESERVADO_RESERVA_NAO_ENCONTRADA"));
        requisitar(post(RESERVAS).contentType(APPLICATION_JSON).content(reserva(viagem, "10.00")), bia)
                .andExpect(status().isNotFound());
        requisitar(get(BASE), bia).andExpect(status().isOk())
                .andExpect(jsonPath("$.propositos.length()").value(1))
                .andExpect(jsonPath("$.propositos[0].id").value(casa))
                .andExpect(jsonPath("$.reservasPendentes.length()").value(1))
                .andExpect(jsonPath("$.reservasPendentes[0].propositoId").value(casa));
        requisitar(post(RESERVAS).contentType(APPLICATION_JSON).content(reserva(viagem, "1.001")), ana)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valorReservado").exists());
        requisitar(post(RESERVAS).contentType(APPLICATION_JSON).content(reserva(viagem, "0.00")), ana)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valorDiferenteDeZero").exists());
        requisitar(post(PROPOSITOS).header("Accept-Language", "en-US").contentType(APPLICATION_JSON).content("""
                {"nome":"  ","valorEstimado":-1}
                """), ana).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.nome").value("O nome do propósito é obrigatório."))
                .andExpect(jsonPath("$.erros.valorEstimado").exists())
                .andExpect(jsonPath("$.erros.localReserva").exists());
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO reservas_pendentes (usuario_id, proposito_id, valor_reservado) VALUES (?, ?, 10)
                """, bia.id(), viagem)).isInstanceOf(DataIntegrityViolationException.class);

        requisitar(post(APLICAR), bia).andExpect(status().isNoContent());
        requisitar(get(RESUMO), bia)
                .andExpect(jsonPath("$.propositos.totalReservado").value("10.10"))
                .andExpect(jsonPath("$.valorEsperado").value("0.00"));
        requisitar(get(RESUMO), ana)
                .andExpect(jsonPath("$.propositos.totalReservado").value("0.00"))
                .andExpect(jsonPath("$.reservasPendentes.totalReservado").value("20.00"))
                .andExpect(jsonPath("$.valorEsperado").value("-4.10"));
        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM propositos_reserva WHERE usuario_id = ?", Long.class, ana.id()))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reservas_pendentes WHERE usuario_id = ?", Long.class, ana.id()))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM capital_reservado_configuracoes WHERE usuario_id = ?",
                Long.class, ana.id())).isZero();
    }

    @Test
    void aplicaUmaUnicaVezComRequisicoesSimultaneas() throws Exception {
        var conta = entrar("ana@example.com");
        long viagem = criar(conta, PROPOSITOS, proposito("Viagem", "RENDA_FIXA"));
        criarReserva(conta, viagem, "99999999999999999.99");
        criarReserva(conta, viagem, "0.02");

        var prontas = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> aplicarEmConcorrencia(conta, prontas));
            var segunda = executor.submit(() -> aplicarEmConcorrencia(conta, prontas));
            primeira.get(15, TimeUnit.SECONDS);
            segunda.get(15, TimeUnit.SECONDS);
        }
        requisitar(get(RESUMO), conta)
                .andExpect(jsonPath("$.propositos.totalReservado").value("100000000000000000.01"))
                .andExpect(jsonPath("$.reservasPendentes.totalReservado").value("0.00"));
    }

    private ResultActions aplicarEmConcorrencia(Conta conta, CountDownLatch prontas) throws Exception {
        prontas.countDown();
        assertThat(prontas.await(5, TimeUnit.SECONDS)).isTrue();
        return requisitar(post(APLICAR), conta).andExpect(status().isNoContent());
    }

    private long criarReserva(Conta conta, long propositoId, String valor) throws Exception {
        return criar(conta, RESERVAS, reserva(propositoId, valor));
    }

    private long criar(Conta conta, String caminho, String json) throws Exception {
        var resposta = requisitar(post(caminho).contentType(APPLICATION_JSON).content(json), conta)
                .andExpect(status().isCreated()).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo("http://localhost" + caminho + "/" + id);
        return id.longValue();
    }

    private static String proposito(String nome, String local) {
        return """
                {"nome":"%s","localReserva":"%s"}
                """.formatted(nome, local);
    }

    private static String reserva(long propositoId, String valor) {
        return """
                {"propositoId":%d,"valorReservado":"%s"}
                """.formatted(propositoId, valor);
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
