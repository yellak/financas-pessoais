package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TransacaoIntegrationTest {

    private static final String EXTRATO = "/api/transacoes";
    private static final String SALDO_ATUAL = EXTRATO + "/saldo-atual";
    private static final String RESUMO_MENSAL = EXTRATO + "/resumo-mensal";
    private static final String ITEM = EXTRATO + "/{id}";
    private static final String IMPORTACAO = EXTRATO + "/importacao";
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
    void criaConsultaEAtualizaSomenteNaContaDaSessao() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long trabalho = categoria(ana, "Trabalho");
        long categoriaBia = categoria(bia, "Mercado");
        long id = criar(ana, mercado, "2026-11-04", "Mercado", "-52.90");

        requisitar(get(ITEM, id), ana).andExpect(status().isOk()).andExpect(jsonPath("$.usuarioId").value(ana.id()))
                .andExpect(jsonPath("$.data").value("2026-11-04")).andExpect(jsonPath("$.valor").value(-52.90));
        requisitar(get(ITEM, id), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TRANSACAO_NAO_ENCONTRADA"));
        requisitar(get(EXTRATO), bia).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        requisitar(put(ITEM, id).contentType(APPLICATION_JSON).content(json(categoriaBia, "2026-11-05", "Compra", "-3")), bia)
                .andExpect(status().isNotFound());
        requisitar(post(EXTRATO).contentType(APPLICATION_JSON).content(json(categoriaBia, "2026-11-05", "Compra", "-3")), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));
        requisitar(put(ITEM, id).contentType(APPLICATION_JSON).content(json(categoriaBia, "2026-11-05", "Compra", "-3")), ana)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));

        requisitar(put(ITEM, id).contentType(APPLICATION_JSON).content(json(trabalho, "2026-11-06", "Projeto", "130.10")), ana)
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value(130.10));
        requisitar(get(ITEM, id), ana).andExpect(status().isOk()).andExpect(jsonPath("$.categoriaId").value(trabalho))
                .andExpect(jsonPath("$.data").value("2026-11-06")).andExpect(jsonPath("$.descricao").value("Projeto"));
    }

    @Test
    void excluiSomenteTransacaoDaPropriaContaComCsrf() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long id = criar(ana, mercado, "2026-11-04", "Mercado", "-52.90");

        mvc.perform(delete(ITEM, id)).andExpect(status().isUnauthorized());
        mvc.perform(delete(ITEM, id).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(delete(ITEM, id), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TRANSACAO_NAO_ENCONTRADA"));
        requisitar(delete(ITEM, id), ana).andExpect(status().isNoContent()).andExpect(content().string(""));
        requisitar(get(ITEM, id), ana).andExpect(status().isNotFound());
        requisitar(delete(ITEM, id), ana).andExpect(status().isNotFound());
        requisitar(get(EXTRATO), ana).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        requisitar(get("/api/categorias/{id}", mercado), ana).andExpect(status().isOk());
    }

    @Test
    void resumeMesPorContaComRankingDeGastosLiquidosESaldoDeHoje() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long trabalho = categoria(ana, "Trabalho");
        criar(ana, mercado, "2024-02-01", "Compra", "-30.50");
        criar(ana, mercado, "2024-02-29", "Compra", "-20.00");
        criar(ana, mercado, "2024-02-29", "Reembolso", "48.50");
        criar(ana, trabalho, "2024-02-01", "Salário", "100.00");
        for (int i = 1; i <= 5; i++) {
            criar(ana, categoria(ana, "Categoria " + i), "2024-02-01", "Compra", "-" + i);
        }
        criar(ana, mercado, "2024-01-31", "Mês anterior", "-10.00");
        criar(ana, mercado, "2024-03-01", "Mês posterior", "-15.00");
        criar(ana, mercado, "2024-04-01", "Compra", "-10.00");
        criar(ana, mercado, "2024-04-02", "Reembolso integral", "10.00");
        criar(ana, trabalho, "2024-04-01", "Salário", "3.00");
        criar(bia, categoria(bia, "Mercado"), "2024-02-01", "Outra conta", "-500.00");

        requisitar(get(RESUMO_MENSAL).param("competencia", "2024-02"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.competencia").value("2024-02"))
                .andExpect(jsonPath("$.entradas").value("148.50"))
                .andExpect(jsonPath("$.saidas").value("65.50"))
                .andExpect(jsonPath("$.resultado").value("83.00"))
                .andExpect(jsonPath("$.gastosPorCategoria[*].nome",
                        contains("Categoria 5", "Categoria 4", "Categoria 3", "Mercado", "Categoria 2")))
                .andExpect(jsonPath("$.gastosPorCategoria[3].valor").value("2.00"))
                .andExpect(jsonPath("$.saldoAtual.data").value(DataSaldo.hoje().toString()))
                .andExpect(jsonPath("$.saldoAtual.valor").value("61.00"));
        requisitar(get(RESUMO_MENSAL).param("competencia", "2024-04"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("3.00"))
                .andExpect(jsonPath("$.gastosPorCategoria").isEmpty())
                .andExpect(jsonPath("$.saldoAtual.valor").value("61.00"));
    }

    @Test
    void paginaECombinaFiltrosComLimitesEComparacoesExatos() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long trabalho = categoria(ana, "Trabalho");
        criar(ana, mercado, "2026-11-03", "Mercado", "-40");
        long inicio = criar(ana, mercado, "2026-11-04", "Compra MERCADO 10%_", "-40");
        long fim = criar(ana, mercado, "2026-11-05", "Compra mercado 10ab", "-20");
        long receita = criar(ana, trabalho, "2026-11-05", "Serviço", "30");
        criar(bia, categoria(bia, "Mercado"), "2026-11-06", "Mercado", "-30");

        requisitar(get(EXTRATO).param("tamanho", "1"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].id").value(receita)).andExpect(jsonPath("$.totalPaginas").value(4));
        requisitar(get(EXTRATO).param("tamanho", "1").param("pagina", "1"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].id").value(fim)).andExpect(jsonPath("$.totalElementos").value(4));

        buscar(ana, """
                {"pagina":1,"tamanho":1,"filtros":[
                  {"campo":"DATA","operacao":"MAIOR_OU_IGUAL","valor":"2026-11-04"},
                  {"campo":"DATA","operacao":"MENOR_OU_IGUAL","valor":"2026-11-05"},
                  {"campo":"CATEGORIA","operacao":"IGUAL","valor":"MeRcAdO"},
                  {"campo":"DESCRICAO","operacao":"CONTEM","valor":"MeRcAdO"},
                  {"campo":"VALOR","operacao":"MAIOR_OU_IGUAL","valor":"-40"},
                  {"campo":"VALOR","operacao":"MENOR_OU_IGUAL","valor":"-20"}
                ]}
                """)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.itens[0].id").value(inicio))
                .andExpect(jsonPath("$.variacaoSaldo.inicio").value("2026-11-04"))
                .andExpect(jsonPath("$.variacaoSaldo.fim").value("2026-11-05"))
                .andExpect(jsonPath("$.variacaoSaldo.valor").value("-60.00"));
        buscar(ana, """
                {"filtros":[
                  {"campo":"DESCRICAO","operacao":"CONTEM","valor":" 10%_"},
                  {"campo":"CATEGORIA","operacao":"CONTEM","valor":"TrAB","negar":true},
                  {"campo":"VALOR","operacao":"MENOR","valor":"-20"}
                ]}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1)).andExpect(jsonPath("$.itens[0].id").value(inicio));
        buscar(ana, """
                {"filtros":[
                  {"campo":"VALOR","operacao":"MAIOR","valor":"0","negar":true},
                  {"campo":"VALOR","operacao":"IGUAL","valor":"-20.00"},
                  {"campo":"DESCRICAO","operacao":"IGUAL","valor":"compra MERCADO 10AB"}
                ]}
                """)
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens[0].id").value(fim))
                .andExpect(jsonPath("$.totalElementos").value(1));
        buscar(ana, """
                {"filtros":[
                  {"campo":"DATA","operacao":"MAIOR","valor":"2026-11-04"},
                  {"campo":"CATEGORIA","operacao":"CONTEM","valor":"CADO"},
                  {"campo":"DESCRICAO","operacao":"CONTEM","valor":"10%_","negar":true}
                ]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.itens[0].id").value(fim))
                .andExpect(jsonPath("$.variacaoSaldo").isEmpty());
    }

    @Test
    void filtraGruposPelasCategoriasDaContaSemDuplicarTransacoes() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long transporte = categoria(ana, "Transporte");
        long trabalho = categoria(ana, "Trabalho");
        long mercadoBia = categoria(bia, "Mercado");
        criarGrupo(ana, "Diversos", mercado, transporte);
        criarGrupo(ana, "Diversos extras", mercado);
        criarGrupo(bia, "Diversos", mercadoBia);
        criar(bia, mercadoBia, "2020-12-04", "Outra conta", "-500");
        long compra = criar(ana, mercado, "2020-12-04", "Compra", "-50");
        long corrida = criar(ana, transporte, "2020-12-03", "Corrida", "-20");
        long salario = criar(ana, trabalho, "2020-12-02", "Salário", "100");

        buscar(ana, """
                {"tamanho":1,"pagina":1,"filtros":[
                  {"campo":"GRUPO_ORCAMENTARIO","operacao":"IGUAL","valor":"dIvErSoS"},
                  {"campo":"DATA","operacao":"MENOR_OU_IGUAL","valor":"2020-12-04"}
                ]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.itens[0].id").value(corrida))
                .andExpect(jsonPath("$.saldo.valor").value("30.00"))
                .andExpect(jsonPath("$.variacaoSaldo").isEmpty());
        buscar(ana, """
                {"filtros":[{"campo":"GRUPO_ORCAMENTARIO","operacao":"CONTEM","valor":"VERS"}]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.itens[0].id").value(compra))
                .andExpect(jsonPath("$.itens[1].id").value(corrida));
        buscar(ana, """
                {"filtros":[{"campo":"GRUPO_ORCAMENTARIO","operacao":"IGUAL","valor":"Diversos","negar":true}]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.itens[0].id").value(salario));

        criar(ana, mercado, "2020-12-04", "Reembolso", "80.50");
        buscar(ana, """
                {"pagina":1,"tamanho":1,"filtros":[
                  {"campo":"DATA","operacao":"MENOR","valor":"2020-12-02","negar":true},
                  {"campo":"DATA","operacao":"MENOR","valor":"2020-12-05"},
                  {"campo":"DATA","operacao":"IGUAL","valor":"2020-12-03","negar":true},
                  {"campo":"GRUPO_ORCAMENTARIO","operacao":"CONTEM","valor":"VERS"}
                ]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.itens[0].id").value(compra))
                .andExpect(jsonPath("$.variacaoSaldo.inicio").value("2020-12-02"))
                .andExpect(jsonPath("$.variacaoSaldo.fim").value("2020-12-04"))
                .andExpect(jsonPath("$.variacaoSaldo.valor").value("30.50"));
    }

    @Test
    void calculaSaldoAteDataDeReferenciaComTodosOsLancamentosDaPropriaConta() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        LocalDate inicio = hoje.minusDays(3);
        LocalDate fim = hoje.minusDays(2);
        long mercado = categoria(ana, "Mercado");
        long trabalho = categoria(ana, "Trabalho");

        requisitar(get(EXTRATO), ana).andExpect(status().isOk()).andExpect(jsonPath("$.saldo.valor").value("0.00"));
        criar(ana, trabalho, hoje.minusDays(5).toString(), "Recebimento anterior", "100.50");
        criar(ana, mercado, inicio.toString(), "Compra", "-25.15");
        criar(ana, mercado, hoje.toString(), "Compra de hoje", "-100.25");
        criar(ana, mercado, hoje.plusDays(1).toString(), "Lançamento futuro", "1000");
        criar(bia, categoria(bia, "Mercado"), inicio.toString(), "Outro usuário", "10000");

        requisitar(get(EXTRATO).param("tamanho", "1"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo.atual").value(true))
                .andExpect(jsonPath("$.saldo.data").value(hoje.toString()))
                .andExpect(jsonPath("$.saldo.valor").value("-24.90"));
        buscar(ana, """
                {"filtros":[
                  {"campo":"DATA","operacao":"MAIOR_OU_IGUAL","valor":"%s"},
                  {"campo":"DATA","operacao":"MENOR","valor":"%s"},
                  {"campo":"CATEGORIA","operacao":"IGUAL","valor":"Mercado"}
                ]}
                """.formatted(inicio, fim.plusDays(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.saldo.atual").value(false))
                .andExpect(jsonPath("$.saldo.data").value(fim.toString()))
                .andExpect(jsonPath("$.saldo.valor").value("75.35"))
                .andExpect(jsonPath("$.variacaoSaldo.valor").value("-25.15"));
        buscar(ana, """
                {"filtros":[
                  {"campo":"DATA","operacao":"MAIOR_OU_IGUAL","valor":"%s","negar":true},
                  {"campo":"DATA","operacao":"IGUAL","valor":"%s","negar":true}
                ]}
                """.formatted(hoje, hoje.minusDays(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saldo.data").value(fim.toString()));
        buscar(ana, """
                {"filtros":[{"campo":"DATA","operacao":"MAIOR","valor":"%s"}]}
                """.formatted(hoje))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saldo.atual").value(true))
                .andExpect(jsonPath("$.saldo.valor").value("-24.90"))
                .andExpect(jsonPath("$.variacaoSaldo").isEmpty());
        buscar(ana, """
                {"filtros":[{"campo":"DATA","operacao":"IGUAL","valor":"%s"}]}
                """.formatted(fim))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0))
                .andExpect(jsonPath("$.variacaoSaldo.valor").value("0.00"));
        buscar(ana, """
                {"filtros":[{"campo":"DATA","operacao":"IGUAL","valor":"%s"}]}
                """.formatted(hoje))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saldo.atual").value(true))
                .andExpect(jsonPath("$.saldo.valor").value("-24.90"))
                .andExpect(jsonPath("$.variacaoSaldo.inicio").value(hoje.toString()))
                .andExpect(jsonPath("$.variacaoSaldo.fim").value(hoje.toString()))
                .andExpect(jsonPath("$.variacaoSaldo.valor").value("-100.25"));
        buscar(ana, """
                {"filtros":[
                  {"campo":"DATA","operacao":"IGUAL","valor":"%s"},
                  {"campo":"DATA","operacao":"IGUAL","valor":"%s","negar":true}
                ]}
                """.formatted(hoje, hoje))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saldo").hasJsonPath())
                .andExpect(jsonPath("$.saldo").isEmpty())
                .andExpect(jsonPath("$.variacaoSaldo").isEmpty());
    }

    @Test
    void ajustaSaldoInicialParaAtingirSaldoAtualDesejado() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");

        mvc.perform(get(SALDO_ATUAL)).andExpect(status().isUnauthorized());
        mvc.perform(put(SALDO_ATUAL).session(ana.sessao()).contentType(APPLICATION_JSON).content("{\"valor\":\"330.27\"}"))
                .andExpect(status().isForbidden());
        requisitar(get(SALDO_ATUAL), ana).andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("0.00"));

        criar(ana, mercado, "2020-01-02", "Recebimento", "100.12");
        criar(ana, mercado, "2020-01-03", "Compra", "-20.25");
        criar(ana, mercado, DataSaldo.hoje().plusDays(1).toString(), "Compra futura", "-5.00");
        requisitar(get(SALDO_ATUAL), ana).andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("79.87"));
        requisitar(put(SALDO_ATUAL).contentType(APPLICATION_JSON).content("{\"valor\":\"330.27\"}"), ana)
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("330.27"));
        requisitar(get(SALDO_ATUAL), bia).andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("0.00"));
        assertThat(jdbc.queryForObject("SELECT valor FROM saldos_iniciais WHERE usuario_id = ?", BigDecimal.class, ana.id()))
                .isEqualByComparingTo("250.40");
        requisitar(get(EXTRATO), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.saldo.valor").value("330.27"));
        buscar(ana, """
                {"filtros":[{"campo":"DATA","operacao":"IGUAL","valor":"2020-01-02"}]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.saldo.valor").value("350.52"));

        requisitar(put(SALDO_ATUAL).contentType(APPLICATION_JSON).content("{\"valor\":\"50.001\"}"), ana)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valor").exists());
        requisitar(put(SALDO_ATUAL).contentType(APPLICATION_JSON).content("{\"valor\":\"-12345678901234567.89\"}"), ana)
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("-12345678901234567.89"));
        requisitar(get(SALDO_ATUAL), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value("-12345678901234567.89"));
        requisitar(put(SALDO_ATUAL).contentType(APPLICATION_JSON).content("{\"valor\":\"0\"}"), ana)
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("0.00"));
        requisitar(get(EXTRATO), ana).andExpect(status().isOk()).andExpect(jsonPath("$.saldo.valor").value("0.00"));
        criar(ana, mercado, "2020-01-04", "Lançamento novo", "10.00");
        requisitar(get(EXTRATO), ana).andExpect(status().isOk()).andExpect(jsonPath("$.saldo.valor").value("10.00"));

        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saldos_iniciais WHERE usuario_id = ?", Long.class, ana.id())).isZero();
    }

    @Test
    void ajustaSaldoQuandoASomaSuperaAPrecisaoDeUmaTransacao() throws Exception {
        Conta ana = entrar("ana@example.com");
        long categoria = categoria(ana, "Trabalho");
        criar(ana, categoria, "2020-01-01", "Recebimento", "99999999999999999.99");
        criar(ana, categoria, "2020-01-02", "Recebimento", "99999999999999999.99");
        requisitar(get(SALDO_ATUAL), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value("199999999999999999.98"));
        requisitar(put(SALDO_ATUAL).contentType(APPLICATION_JSON).content("{\"valor\":\"0.05\"}"), ana)
                .andExpect(status().isOk());
        requisitar(get(SALDO_ATUAL), ana).andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("0.05"));
    }

    @Test
    void ordenaTodasAsTransacoesAntesDePaginar() throws Exception {
        Conta ana = entrar("ana@example.com");
        long zulu = categoria(ana, "Zulu");
        long alfa = categoria(ana, "alfa");
        long primeira = criar(ana, zulu, "2026-11-04", "Compra ALFA", "50");
        long segunda = criar(ana, alfa, "2026-11-03", "Compra Zulu", "-10");
        long terceira = criar(ana, alfa, "2026-11-05", "Compra beta", "-100");

        assertThat(ordenar(ana, "DATA", "ASC")).containsExactly(segunda, primeira, terceira);
        assertThat(ordenar(ana, "DATA", "DESC")).containsExactly(terceira, primeira, segunda);
        assertThat(ordenar(ana, "CATEGORIA", "ASC")).containsExactly(segunda, terceira, primeira);
        assertThat(ordenar(ana, "CATEGORIA", "DESC")).containsExactly(primeira, terceira, segunda);
        assertThat(ordenar(ana, "DESCRICAO", "ASC")).containsExactly(primeira, terceira, segunda);
        assertThat(ordenar(ana, "DESCRICAO", "DESC")).containsExactly(segunda, terceira, primeira);
        assertThat(ordenar(ana, "VALOR", "ASC")).containsExactly(terceira, segunda, primeira);
        assertThat(ordenar(ana, "VALOR", "DESC")).containsExactly(primeira, segunda, terceira);

        buscar(ana, """
                {"ordenarPor":"CATEGORIA","pagina":1,"tamanho":1,
                 "filtros":[{"campo":"CATEGORIA","operacao":"CONTEM","valor":"a"}]}
                """)
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens[0].id").value(terceira))
                .andExpect(jsonPath("$.totalElementos").value(2));
    }

    private ResultActions buscar(Conta conta, String corpo) throws Exception {
        return requisitar(post(EXTRATO + "/busca").contentType(APPLICATION_JSON).content(corpo), conta);
    }

    private void criarGrupo(Conta conta, String nome, Long... categorias) throws Exception {
        requisitar(post("/api/grupos-orcamentarios").contentType(APPLICATION_JSON).content("""
                {"nome":"%s","categoriaIds":%s}
                """.formatted(nome, List.of(categorias))), conta).andExpect(status().isCreated());
    }

    @Test
    void bancoProtegeVinculosEntreContasEPreservaACascataDaConta() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long id = criar(ana, mercado, "2026-11-04", "Compra", "-50");

        assertThatThrownBy(() -> jdbc.update("UPDATE transacoes SET usuario_id = ? WHERE id = ?", bia.id(), id))
                .isInstanceOf(DataIntegrityViolationException.class);
        requisitar(delete("/api/categorias/{id}", mercado), ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_EM_USO"));
        jdbc.update("DELETE FROM usuarios WHERE id = ?", ana.id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes WHERE id = ?", Long.class, id)).isZero();
        requisitar(get(EXTRATO), ana).andExpect(status().isUnauthorized());
        assertThat(ana.sessao().isInvalid()).isTrue();
    }

    @Test
    void importaOfxLegadoEmRevisaoEIgnoraDuplicatasDaMesmaConta() throws Exception {
        Conta ana = entrar("ana@example.com");
        Conta bia = entrar("bia@example.com");
        long categoria = categoria(ana, "Alimentação");
        String arquivo = ofxLegado("001", "0123", "004567-8", "<FITID>000425", 2);
        var lote = anexar(ana, arquivo, Charset.forName("windows-1252"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.length()").value(1))
                .andExpect(jsonPath("$.transacoes[0].descricao").value("Padaria Açúcar"))
                .andExpect(jsonPath("$.transacoes[0].data").value("2026-11-10"))
                .andExpect(jsonPath("$.transacoes[0].valor").value("-25.00"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(lote, "$.id");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Long.class)).isZero();
        var dados = json(categoria, "2026-11-11", "Descrição revisada", "\"-29.90\"");
        finalizar(bia, id, dados).andExpect(status().isNotFound());
        finalizar(ana, id, dados).andExpect(status().isOk()).andExpect(jsonPath("$.inseridas").value(1));
        assertThat(jdbc.queryForMap("""
                SELECT conta_origem_id, codigo_transacao, descricao, valor FROM transacoes
                """)).containsEntry("conta_origem_id", "001;0123;004567-8")
                .containsEntry("codigo_transacao", "000425").containsEntry("descricao", "Descrição revisada")
                .containsEntry("valor", new BigDecimal("-29.90"));

        anexar(ana, arquivo, Charset.forName("windows-1252")).andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes").isEmpty());
        anexar(bia, arquivo, Charset.forName("windows-1252")).andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.length()").value(1));
        anexar(ana, ofxLegado("001", "0123", "004567-9", "<FITID>000425", 1),
                Charset.forName("windows-1252")).andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.length()").value(1));
    }

    @Test
    void finalizaSomenteOsLancamentosMantidosPreservandoAIdentificacaoDoOfx() throws Exception {
        Conta ana = entrar("ana@example.com");
        long categoria = categoria(ana, "Alimentação");
        String arquivo = ofxLegado("001", "0123", "004567-8", "<FITID>000425", 1)
                .replace("</BANKTRANLIST>", """
                        <STMTTRN>
                        <TRNTYPE>DEBIT
                        <DTPOSTED>20261110231500[-3:BRT]
                        <TRNAMT>-35.00
                        <FITID>000426
                        <NAME>Mercado
                        </STMTTRN>
                        </BANKTRANLIST>
                        """);
        Charset charset = Charset.forName("windows-1252");
        String id = JsonPath.read(anexar(ana, arquivo, charset).andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.length()").value(2))
                .andExpect(jsonPath("$.transacoes[1].descricao").value("Mercado"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String dados = json(categoria, "2026-11-10", "Mercado revisado", "-35");
        String corpo = "{\"transacoes\":[%s],\"indicesRemovidos\":%s}";

        finalizar(ana, id, dados).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("OFX_LOTE_INCOMPLETO"));
        enviarFinalizacao(ana, id, corpo.formatted(dados, "[0,0]")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("OFX_REMOCOES_INVALIDAS"));
        enviarFinalizacao(ana, id, corpo.formatted(dados, "[2]")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("OFX_REMOCOES_INVALIDAS"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Long.class)).isZero();

        enviarFinalizacao(ana, id, corpo.formatted(dados, "[0]")).andExpect(status().isOk())
                .andExpect(jsonPath("$.inseridas").value(1)).andExpect(jsonPath("$.ignoradas").value(0));
        assertThat(jdbc.queryForMap("SELECT codigo_transacao, descricao FROM transacoes"))
                .containsEntry("codigo_transacao", "000426").containsEntry("descricao", "Mercado revisado");
        anexar(ana, arquivo, charset).andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.length()").value(1))
                .andExpect(jsonPath("$.transacoes[0].descricao").value("Padaria Açúcar"));
    }

    @Test
    void descartaOfxXmlSemGravarEPermiteRepetirAFinalizacaoSemFitid() throws Exception {
        Conta ana = entrar("ana@example.com");
        long categoria = categoria(ana, "Alimentação");
        String arquivo = """
                <?xml version="1.0" encoding="UTF-8"?>
                <?OFX OFXHEADER="200" VERSION="220" SECURITY="NONE" OLDFILEUID="NONE" NEWFILEUID="NONE"?>
                <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS>
                  <CURDEF>BRL</CURDEF>
                  <BANKACCTFROM><BANKID>001</BANKID><ACCTID>00001234</ACCTID></BANKACCTFROM>
                  <BANKTRANLIST><STMTTRN>
                    <DTPOSTED>20261110</DTPOSTED><TRNAMT>-25.00</TRNAMT>
                    <NAME/><MEMO>Mercado e padaria</MEMO>
                  </STMTTRN></BANKTRANLIST>
                </STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
                """;
        String id = JsonPath.read(anexar(ana, arquivo, StandardCharsets.UTF_8)
                .andExpect(status().isOk()).andExpect(jsonPath("$.transacoes[0].descricao").value("Mercado e padaria"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        requisitar(delete(IMPORTACAO + "/{id}", id), ana).andExpect(status().isNoContent());
        String dados = json(categoria, "2026-11-10", "Mercado e padaria", "-25");
        finalizar(ana, id, dados).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Long.class)).isZero();

        String novoId = JsonPath.read(anexar(ana, arquivo, StandardCharsets.UTF_8).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
        finalizar(ana, novoId, dados).andExpect(status().isOk()).andExpect(jsonPath("$.inseridas").value(1));
        finalizar(ana, novoId, dados).andExpect(status().isOk()).andExpect(jsonPath("$.inseridas").value(1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT conta_origem_id, codigo_transacao FROM transacoes"))
                .containsEntry("conta_origem_id", "001;;00001234").containsEntry("codigo_transacao", null);
        anexar(ana, "arquivo inválido", StandardCharsets.UTF_8).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("OFX_ARQUIVO_INVALIDO"));
    }

    @Test
    void revalidaIdentificacaoNoBancoNaFinalizacao() throws Exception {
        Conta ana = entrar("ana@example.com");
        long categoria = categoria(ana, "Alimentação");
        String arquivo = ofxLegado("001", "0123", "004567-8", "<FITID>000425", 1);
        String id = JsonPath.read(anexar(ana, arquivo, Charset.forName("windows-1252")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
        jdbc.update("""
                INSERT INTO transacoes (usuario_id, categoria_id, data, descricao, valor, conta_origem_id, codigo_transacao)
                VALUES (?, ?, DATE '2026-11-10', 'Importada em outra sessão', -25, '001;0123;004567-8', '000425')
                """, ana.id(), categoria);
        finalizar(ana, id, json(categoria, "2026-11-10", "Revisada", "-25")).andExpect(status().isOk())
                .andExpect(jsonPath("$.inseridas").value(0)).andExpect(jsonPath("$.ignoradas").value(1));
        assertThat(jdbc.queryForObject("SELECT descricao FROM transacoes", String.class))
                .isEqualTo("Importada em outra sessão");
    }

    private String ofxLegado(String banco, String agencia, String conta, String fitid, int quantidade) {
        String lancamento = """
                <STMTTRN>
                <TRNTYPE>DEBIT
                <DTPOSTED>20261110231500[-3:BRT]
                <TRNAMT>-25.00
                %s
                <NAME>Padaria Açúcar
                </STMTTRN>
                """.formatted(fitid);
        return """
                OFXHEADER:100
                DATA:OFXSGML
                VERSION:102
                SECURITY:NONE
                ENCODING:USASCII
                CHARSET:1252
                COMPRESSION:NONE
                OLDFILEUID:NONE
                NEWFILEUID:NONE

                <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS>
                <CURDEF>BRL
                <BANKACCTFROM>
                <BANKID>%s
                <BRANCHID>%s
                <ACCTID>%s
                </BANKACCTFROM>
                <BANKTRANLIST>
                %s
                </BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
                """.formatted(banco, agencia, conta, lancamento.repeat(quantidade));
    }

    private ResultActions anexar(Conta conta, String ofx, Charset charset) throws Exception {
        return requisitar(multipart(IMPORTACAO)
                .file(new MockMultipartFile("arquivo", "extrato.ofx", "application/octet-stream", ofx.getBytes(charset))),
                conta);
    }

    private ResultActions finalizar(Conta conta, String id, String dados) throws Exception {
        return enviarFinalizacao(conta, id, "{\"transacoes\":[" + dados + "]}");
    }

    private ResultActions enviarFinalizacao(Conta conta, String id, String corpo) throws Exception {
        return requisitar(post(IMPORTACAO + "/{id}/finalizar", id).contentType(APPLICATION_JSON).content(corpo), conta);
    }

    private List<Long> ordenar(Conta conta, String campo, String direcao) throws Exception {
        String resposta = requisitar(get(EXTRATO).param("ordenarPor", campo).param("direcao", direcao), conta)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(resposta, "$.itens[*].id");
        return ids.stream().map(Number::longValue).toList();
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

    private long criar(Conta conta, long categoria, String data, String descricao, String valor) throws Exception {
        var resposta = requisitar(post(EXTRATO).contentType(APPLICATION_JSON).content(json(categoria, data, descricao, valor)), conta)
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        return id.longValue();
    }

    private String json(long categoria, String data, String descricao, String valor) {
        return """
                {"categoriaId":%d,"data":"%s","descricao":"%s","valor":%s}
                """.formatted(categoria, data, descricao, valor);
    }

    private ResultActions requisitar(AbstractMockHttpServletRequestBuilder<?> requisicao, Conta conta) throws Exception {
        return mvc.perform(requisicao.session(conta.sessao()).header(conta.csrf().cabecalho(), conta.csrf().token()));
    }

    private record Conta(Long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
