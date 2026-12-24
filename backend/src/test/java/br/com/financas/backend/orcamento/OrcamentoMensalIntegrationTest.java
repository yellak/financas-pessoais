package br.com.financas.backend.orcamento;

import java.math.BigDecimal;
import java.time.LocalDate;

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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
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
class OrcamentoMensalIntegrationTest {

    private static final String LISTA = "/api/orcamentos-mensais";
    private static final String ACOMPANHAMENTO = LISTA + "/acompanhamento";
    private static final String ORCAMENTO = LISTA + "/{orcamentoId}";
    private static final String TRANSACOES_ACOMPANHAMENTO =
            ORCAMENTO + "/acompanhamento/{tipo}/{classificacaoId}/transacoes";
    private static final String ENTRADAS = ORCAMENTO + "/entradas";
    private static final String DESPESAS = ORCAMENTO + "/despesas";
    private static final String ENTRADA = ENTRADAS + "/{id}";
    private static final String DESPESA = DESPESAS + "/{id}";
    private static final String IMPORTAR_PREVISOES = DESPESAS + "/importar-previsoes";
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
    void acompanhaLimitesComGastosLiquidosDoMesPorCategoriaEGrupo() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long mercado = categoria(ana, "Mercado");
        long energia = categoria(ana, "Energia");
        long semLimite = categoria(ana, "Imprevistos");
        long transporte = categoria(ana, "Transporte");
        long grupo = grupo(ana);
        jdbc.update("""
                INSERT INTO grupo_orcamentario_categorias (usuario_id, grupo_id, categoria_id)
                VALUES (?, ?, ?), (?, ?, ?)
                """, ana.id(), grupo, mercado, ana.id(), grupo, energia);
        long id = criarOrcamento(ana, "2024-02");
        requisitar(post(ENTRADAS, id), ana, entrada(mercado, "400.00")).andExpect(status().isCreated());
        requisitar(post(DESPESAS, id), ana, despesa(mercado, "FIXO", "\"valorInformado\":\"100.00\""))
                .andExpect(status().isCreated());
        requisitar(post(DESPESAS, id), ana,
                despesa(mercado, "LISTA_VALORES", "\"itens\":[{\"valor\":\"50.00\",\"comentario\":\"\"}]"))
                .andExpect(status().isCreated());
        requisitar(post(DESPESAS, id), ana, despesaDoGrupo(grupo, "PARCELA", "\"percentualInformado\":\"50\""))
                .andExpect(status().isCreated());
        requisitar(post(DESPESAS, id), ana, despesa(semLimite, "FIXO", "\"valorInformado\":\"0.00\""))
                .andExpect(status().isCreated());
        requisitar(post(DESPESAS, id), ana, despesa(transporte, "FIXO", "\"valorInformado\":\"10.00\""))
                .andExpect(status().isCreated());
        lancarTransacao(ana, mercado, "2024-02-01", "-120.00");
        lancarTransacao(ana, energia, "2024-02-29", "-100.00");
        lancarTransacao(ana, mercado, "2024-02-29", "50.00");
        lancarTransacao(ana, energia, "2024-02-29", "150.00");
        lancarTransacao(ana, transporte, "2024-02-29", "-10.00");
        lancarTransacao(ana, transporte, "2024-02-29", "15.00");
        lancarTransacao(ana, semLimite, "2024-02-29", "-10.00");
        lancarTransacao(ana, mercado, "2024-01-31", "-500.00");
        lancarTransacao(ana, mercado, "2024-03-01", "-500.00");
        lancarTransacao(bia, categoria(bia, "Mercado"), "2024-02-29", "-500.00");

        mvc.perform(get(ACOMPANHAMENTO).param("competencia", "2024-02")).andExpect(status().isUnauthorized());
        requisitar(get(ACOMPANHAMENTO).param("competencia", "2024-13"), ana).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.competencia").exists());
        requisitar(get(ACOMPANHAMENTO).param("competencia", "2024-02"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.orcamentoId").value(id)).andExpect(jsonPath("$.competencia").value("2024-02"))
                .andExpect(jsonPath("$.itens.length()").value(4))
                .andExpect(jsonPath("$.itens[0].classificacao.nome").value("Imprevistos"))
                .andExpect(jsonPath("$.itens[0].percentualUtilizado").value(nullValue()))
                .andExpect(jsonPath("$.itens[0].excedido").value(true))
                .andExpect(jsonPath("$.itens[1].classificacao.nome").value("Mercado"))
                .andExpect(jsonPath("$.itens[1].previsto").value("150.00"))
                .andExpect(jsonPath("$.itens[1].realizado").value("70.00"))
                .andExpect(jsonPath("$.itens[1].percentualUtilizado").value("46.67"))
                .andExpect(jsonPath("$.itens[2].classificacao.tipo").value("GRUPO_ORCAMENTARIO"))
                .andExpect(jsonPath("$.itens[2].classificacao.nome").value("Essenciais"))
                .andExpect(jsonPath("$.itens[2].previsto").value("200.00"))
                .andExpect(jsonPath("$.itens[2].realizado").value("20.00"))
                .andExpect(jsonPath("$.itens[2].percentualUtilizado").value("10.00"))
                .andExpect(jsonPath("$.itens[2].excedido").value(false))
                .andExpect(jsonPath("$.itens[3].classificacao.nome").value("Transporte"))
                .andExpect(jsonPath("$.itens[3].realizado").value("0.00"))
                .andExpect(jsonPath("$.itens[3].percentualUtilizado").value("0.00"));
        requisitar(get(ACOMPANHAMENTO).param("competencia", "2024-02"), bia).andExpect(status().isOk())
                .andExpect(jsonPath("$.orcamentoId").value(nullValue())).andExpect(jsonPath("$.itens").isEmpty());
        requisitar(get(ACOMPANHAMENTO).param("competencia", "2024-03"), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.orcamentoId").value(nullValue())).andExpect(jsonPath("$.itens").isEmpty());

        mvc.perform(get(TRANSACOES_ACOMPANHAMENTO, id, "CATEGORIA", mercado))
                .andExpect(status().isUnauthorized());
        requisitar(get(TRANSACOES_ACOMPANHAMENTO, id, "CATEGORIA", mercado), bia)
                .andExpect(status().isNotFound());
        requisitar(get(TRANSACOES_ACOMPANHAMENTO, id, "CATEGORIA", energia), ana)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ORCAMENTO_CLASSIFICACAO_NAO_ENCONTRADA"));
        requisitar(get(TRANSACOES_ACOMPANHAMENTO, id, "CATEGORIA", mercado), ana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].valor", contains("50.00", "-120.00")))
                .andExpect(jsonPath("$[*].data", contains("2024-02-29", "2024-02-01")))
                .andExpect(jsonPath("$[*].categoriaNome", contains("Mercado", "Mercado")))
                .andExpect(jsonPath("$[0].descricao").exists())
                .andExpect(jsonPath("$[0].id").isNumber());
        requisitar(get(TRANSACOES_ACOMPANHAMENTO, id, "GRUPO_ORCAMENTARIO", grupo), ana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].valor", contains("150.00", "50.00", "-100.00", "-120.00")))
                .andExpect(jsonPath("$[*].categoriaNome", contains("Energia", "Mercado", "Energia", "Mercado")));
        requisitar(get(TRANSACOES_ACOMPANHAMENTO, id, "CATEGORIA", transporte), ana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].valor", contains("15.00", "-10.00")));
    }

    @Test
    void criaCompetenciasFuturasEListaResumosPorAno() throws Exception {
        var conta = entrar("ana@example.com");
        requisitar(get(LISTA), conta).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        criarOrcamento(conta, "2035-12");
        long janeiro = criarOrcamento(conta, "2036-01");
        long fevereiro = criarOrcamento(conta, "2036-02");
        requisitar(post(LISTA), conta, "{\"competencia\":\"2036-01\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ORCAMENTO_COMPETENCIA_DUPLICADA"));
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[2].competencia").value("2035-12"));
        requisitar(get(LISTA).param("ano", "2036"), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(fevereiro))
                .andExpect(jsonPath("$[1].competencia").value("2036-01"))
                .andExpect(jsonPath("$[1].totalEntradas").value("0.00"));
        requisitar(get(ORCAMENTO, janeiro), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.entradas").isEmpty()).andExpect(jsonPath("$.despesas").isEmpty());
        assertThat(jdbc.queryForObject("SELECT competencia FROM orcamentos_mensais WHERE id = ?", LocalDate.class,
                janeiro)).isEqualTo(LocalDate.of(2036, 1, 1));
    }

    @Test
    void calculaOsTresTiposERecalculaParcelaAoMudarEntradasOuBase() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        long categoria = categoria(conta);
        long percentual = idCriado(requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "PARCELA", "\"percentualInformado\":\"10\""))
                .andExpect(jsonPath("$.valor").value("0.00"))
                .andExpect(jsonPath("$.percentual").value("10")), orcamentoUrl(orcamento) + "/despesas");
        long entrada = idCriado(requisitar(post(ENTRADAS, orcamento), conta, entrada(categoria, "100.05"))
                .andExpect(jsonPath("$.valor").value("100.05")), orcamentoUrl(orcamento) + "/entradas");
        long fixa = idCriado(requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "FIXO", "\"valorInformado\":\"15.13\"")), orcamentoUrl(orcamento) + "/despesas");
        long lista = idCriado(requisitar(post(DESPESAS, orcamento), conta, despesa(categoria, "LISTA_VALORES",
                "\"itens\":[{\"valor\":\"11.10\",\"comentario\":\"Tênis\"},{\"valor\":\"4.22\",\"comentario\":\"Camiseta\"}]"))
                .andExpect(jsonPath("$.valor").value("15.32")), orcamentoUrl(orcamento) + "/despesas");

        requisitar(get(ORCAMENTO, orcamento), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEntradas").value("100.05"))
                .andExpect(jsonPath("$.totalDespesas").value("40.46"))
                .andExpect(jsonPath("$.saldoPrevisto").value("59.59"))
                .andExpect(jsonPath("$.despesas[0].valor").value("10.01"))
                .andExpect(jsonPath("$.despesas[2].itens[0].comentario").value("Tênis"))
                .andExpect(jsonPath("$.despesas[2].itens[1].valor").value("4.22"));
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalDespesas").value("40.46"));
        assertThat(jdbc.queryForObject("SELECT jsonb_typeof(itens) FROM orcamento_despesas WHERE id = ?",
                String.class, lista)).isEqualTo("array");

        requisitar(put(ENTRADA, orcamento, entrada), conta, entrada(categoria, "300"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("300.00"));
        requisitar(get(ENTRADA, orcamento, entrada), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoriaNome").value("Outros"));
        requisitar(get(DESPESA, orcamento, percentual), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value("30.00"));
        requisitar(put(DESPESA, orcamento, percentual), conta,
                despesa(categoria, "PARCELA", "\"valorInformado\":\"100.00\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.percentual").value("33.333333"))
                .andExpect(jsonPath("$.percentualInformado").value(nullValue()));
        requisitar(delete(ENTRADA, orcamento, entrada), conta).andExpect(status().isNoContent());
        requisitar(get(DESPESA, orcamento, percentual), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value("100.00")).andExpect(jsonPath("$.percentual").value(nullValue()));

        requisitar(put(DESPESA, orcamento, lista), conta, despesa(categoria, "LISTA_VALORES", "\"itens\":[]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("0.00"));
        requisitar(delete(DESPESA, orcamento, fixa), conta).andExpect(status().isNoContent());
        requisitar(get(ORCAMENTO, orcamento), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.saldoPrevisto").value("-100.00"))
                .andExpect(jsonPath("$.despesas[1].itens").isEmpty());
    }

    @Test
    void validaFormatoCamposCompativeisEItensDaLista() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        long categoria = categoria(conta);
        requisitar(post(LISTA).header("Accept-Language", "en-US"), conta, "{\"competencia\":\"2036-13\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.competencia").value("Informe uma competência válida no formato AAAA-MM."));
        requisitar(get(LISTA).param("ano", "10000"), conta).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ano").exists());
        requisitar(post(ENTRADAS, orcamento), conta, entrada(categoria, "1.001"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.valor").exists());
        requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "PARCELA", "\"valorInformado\":\"1\",\"percentualInformado\":\"1\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.composicaoValida").exists());
        requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "FIXO", "\"valorInformado\":\"1\",\"itens\":[]"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.composicaoValida").exists());
        requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "LISTA_VALORES", "\"itens\":[{\"valor\":\"-1.00\"}]"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros['itens[0].valor']").exists())
                .andExpect(jsonPath("$.erros['itens[0].comentario']").exists());
        requisitar(post(DESPESAS, orcamento), conta,
                despesa(categoria, "LISTA_VALORES", "\"itens\":[null]"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"));
    }

    @Test
    void isolaContasEProtegeVinculosNoBanco() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long orcamento = criarOrcamento(ana, "2036-01");
        long outroOrcamento = criarOrcamento(ana, "2036-02");
        criarOrcamento(bia, "2036-01");
        long categoria = categoria(ana);
        long outraCategoria = categoria(bia);
        long entrada = idCriado(requisitar(post(ENTRADAS, orcamento), ana, entrada(categoria, "10")),
                orcamentoUrl(orcamento) + "/entradas");
        long despesa = idCriado(requisitar(post(DESPESAS, orcamento), ana,
                despesa(categoria, "LISTA_VALORES", "\"itens\":[]")), orcamentoUrl(orcamento) + "/despesas");

        mvc.perform(get(LISTA)).andExpect(status().isUnauthorized());
        mvc.perform(delete(ORCAMENTO, orcamento).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(get(LISTA), bia).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        requisitar(get(ORCAMENTO, orcamento), bia).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ORCAMENTO_NAO_ENCONTRADO"));
        requisitar(delete(ORCAMENTO, orcamento), bia).andExpect(status().isNotFound());
        requisitar(get(DESPESA, orcamento, despesa), bia).andExpect(status().isNotFound());
        requisitar(put(ENTRADA, outroOrcamento, entrada), ana, entrada(categoria, "20"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("ORCAMENTO_ENTRADA_NAO_ENCONTRADA"));
        requisitar(post(ENTRADAS, orcamento), ana, entrada(outraCategoria, "10"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CATEGORIA_NAO_ENCONTRADA"));
        requisitar(delete("/api/categorias/{id}", categoria), ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_EM_USO"));

        assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_entradas SET categoria_id = ? WHERE id = ?",
                outraCategoria, entrada)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_despesas SET usuario_id = ? WHERE id = ?",
                bia.id(), despesa)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE orcamentos_mensais SET competencia = DATE '2036-01-02' WHERE id = ?",
                orcamento)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_despesas SET tipo = 'PARCELA' WHERE id = ?",
                despesa)).isInstanceOf(DataIntegrityViolationException.class);
        for (var itensInvalidos : new String[] {"{}", "[null]", "[{}]", "[{\"valor\":1}]",
                "[{\"valor\":[1],\"comentario\":\"Texto\"}]", "[{\"valor\":1.005,\"comentario\":\"Texto\"}]"}) {
            assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_despesas SET itens = ?::jsonb WHERE id = ?",
                    itensInvalidos, despesa)).isInstanceOf(DataIntegrityViolationException.class);
        }

        requisitar(delete(ORCAMENTO, orcamento), ana).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orcamento_entradas WHERE id = ?", Long.class, entrada)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orcamento_despesas WHERE id = ?", Long.class, despesa)).isZero();
        requisitar(delete("/api/categorias/{id}", categoria), ana).andExpect(status().isNoContent());
    }

    @Test
    void vinculaDespesaAoGrupoEPermiteTrocarParaCategoria() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        long categoria = categoria(conta);
        long grupo = grupo(conta);
        jdbc.update("INSERT INTO grupo_orcamentario_categorias VALUES (?, ?, ?)", conta.id(), grupo, categoria);
        requisitar(post(ENTRADAS, orcamento), conta, entrada(categoria, "500")).andExpect(status().isCreated());
        long despesa = idCriado(requisitar(post(DESPESAS, orcamento), conta,
                despesaDoGrupo(grupo, "PARCELA", "\"percentualInformado\":\"10\""))
                .andExpect(jsonPath("$.categoriaId").value(nullValue()))
                .andExpect(jsonPath("$.grupoOrcamentarioId").value(grupo))
                .andExpect(jsonPath("$.valor").value("50.00")), orcamentoUrl(orcamento) + "/despesas");

        requisitar(get(ORCAMENTO, orcamento), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDespesas").value("50.00"))
                .andExpect(jsonPath("$.despesas[0].grupoOrcamentarioNome").value("Essenciais"));
        requisitar(get(LISTA), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].saldoPrevisto").value("450.00"));
        requisitar(delete("/api/grupos-orcamentarios/{id}", grupo), conta).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_EM_USO"));

        requisitar(put(DESPESA, orcamento, despesa), conta, despesa(categoria, "FIXO", "\"valorInformado\":\"50\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaId").value(categoria));
        requisitar(get(DESPESA, orcamento, despesa), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.grupoOrcamentarioId").value(nullValue()));
        requisitar(delete("/api/grupos-orcamentarios/{id}", grupo), conta).andExpect(status().isNoContent());
    }

    @Test
    void exigeUmUnicoVinculoDaContaNaApiENoBanco() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long orcamento = criarOrcamento(ana, "2036-01");
        long categoria = categoria(ana);
        long grupo = grupo(ana);
        long grupoBia = grupo(bia);
        String valor = "\"valorInformado\":\"100\"";

        requisitar(post(DESPESAS, orcamento), ana, "{\"tipo\":\"FIXO\"," + valor + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.classificacaoValida").exists());
        requisitar(post(DESPESAS, orcamento), ana,
                despesa(categoria, "FIXO", valor + ",\"grupoOrcamentarioId\":" + grupo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.classificacaoValida").exists());
        requisitar(post(DESPESAS, orcamento), ana, despesaDoGrupo(grupoBia, "FIXO", valor))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("GRUPO_ORCAMENTARIO_NAO_ENCONTRADO"));

        long id = idCriado(requisitar(post(DESPESAS, orcamento), ana, despesa(categoria, "FIXO", valor)),
                orcamentoUrl(orcamento) + "/despesas");
        assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_despesas SET categoria_id = NULL WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE orcamento_despesas SET grupo_orcamentario_id = ? WHERE id = ?", grupo, id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE orcamento_despesas SET categoria_id = NULL, grupo_orcamentario_id = ? WHERE id = ?
                """, grupoBia, id)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void migraDespesaLegadaPreservandoOrcamentoValorECategoria() {
        var flyway = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("teste_migracao_despesas");
        flyway.target("10").load().migrate();
        jdbc.update("INSERT INTO teste_migracao_despesas.usuarios (id, email, senha_hash) VALUES (?, ?, ?)",
                1L, "ana@example.com", senhas.encode(SENHA));
        jdbc.update("INSERT INTO teste_migracao_despesas.categorias (id, usuario_id, nome) VALUES (2, 1, 'Mercado')");
        jdbc.update("""
                INSERT INTO teste_migracao_despesas.orcamentos_mensais (id, usuario_id, competencia)
                VALUES (3, 1, DATE '2036-01-01')
                """);
        jdbc.update("""
                INSERT INTO teste_migracao_despesas.orcamento_despesas
                    (id, usuario_id, orcamento_id, categoria_id, tipo, valor_informado)
                VALUES (4, 1, 3, 2, 'FIXO', 45.60)
                """);

        flyway.target("latest").load().migrate();

        assertThat(jdbc.queryForMap("SELECT * FROM teste_migracao_despesas.orcamento_despesas WHERE id = 4"))
                .containsEntry("orcamento_id", 3L).containsEntry("categoria_id", 2L)
                .containsEntry("valor_informado", new BigDecimal("45.60")).containsEntry("grupo_orcamentario_id", null);
    }

    @Test
    void importaTotaisPorCategoriaEGrupoComoNovasDespesasFixas() throws Exception {
        var ana = entrar("ana@example.com");
        var bia = entrar("bia@example.com");
        long orcamento = criarOrcamento(ana, "2036-01");
        long outroOrcamento = criarOrcamento(bia, "2036-01");
        long categoria = categoria(ana);
        long grupo = grupo(ana);
        long despesaExistente = idCriado(requisitar(post(DESPESAS, orcamento), ana,
                despesa(categoria, "FIXO", "\"valorInformado\":\"10.00\"")), orcamentoUrl(orcamento) + "/despesas");

        previsao(ana, categoria, null, "Feira", "20.20");
        previsao(ana, categoria, null, "Compra no mercado", "30.15");
        previsao(ana, null, grupo, "Primeiro gasto em grupo", "3.15");
        previsao(ana, null, grupo, "Segundo gasto em grupo", "1.95");
        previsao(bia, categoria(bia), null, "Outra conta", "500.00");
        mvc.perform(post(IMPORTAR_PREVISOES, orcamento).session(ana.sessao())).andExpect(status().isForbidden());
        requisitar(post(IMPORTAR_PREVISOES, outroOrcamento), ana).andExpect(status().isNotFound());

        requisitar(post(IMPORTAR_PREVISOES, orcamento), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeImportada").value(2))
                .andExpect(jsonPath("$.orcamento.totalDespesas").value("65.45"))
                .andExpect(jsonPath("$.orcamento.despesas.length()").value(3))
                .andExpect(jsonPath("$.orcamento.despesas[0].id").value(despesaExistente))
                .andExpect(jsonPath("$.orcamento.despesas[0].valor").value("10.00"))
                .andExpect(jsonPath("$.orcamento.despesas[1].tipo").value("FIXO"))
                .andExpect(jsonPath("$.orcamento.despesas[1].categoriaId").value(categoria))
                .andExpect(jsonPath("$.orcamento.despesas[1].valorInformado").value("50.35"))
                .andExpect(jsonPath("$.orcamento.despesas[1].itens").value(nullValue()))
                .andExpect(jsonPath("$.orcamento.despesas[2].tipo").value("FIXO"))
                .andExpect(jsonPath("$.orcamento.despesas[2].grupoOrcamentarioId").value(grupo))
                .andExpect(jsonPath("$.orcamento.despesas[2].valorInformado").value("5.10"));

        requisitar(post(IMPORTAR_PREVISOES, orcamento), ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeImportada").value(2))
                .andExpect(jsonPath("$.orcamento.despesas.length()").value(5));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM previsoes_gastos WHERE usuario_id = ?",
                Long.class, ana.id())).isEqualTo(4);
    }

    @Test
    void ofereceImportacaoAoCriarETrataContaSemPrevisoes() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        requisitar(post(IMPORTAR_PREVISOES, orcamento), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeImportada").value(0))
                .andExpect(jsonPath("$.orcamento.despesas").isEmpty());

        long categoria = categoria(conta);
        previsao(conta, categoria, null, "Primeiro gasto na criação", "12.34");
        previsao(conta, categoria, null, "Segundo gasto na criação", "1.01");
        previsao(conta, null, grupo(conta), "Gasto zerado", "0.00");
        long criado = idCriado(requisitar(post(LISTA), conta,
                "{\"competencia\":\"2036-02\",\"importarGastosPrevistos\":true}")
                .andExpect(jsonPath("$.totalDespesas").value("13.35")), LISTA);

        requisitar(get(ORCAMENTO, criado), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.despesas.length()").value(2))
                .andExpect(jsonPath("$.despesas[0].tipo").value("FIXO"))
                .andExpect(jsonPath("$.despesas[0].valor").value("13.35"))
                .andExpect(jsonPath("$.despesas[1].tipo").value("FIXO"))
                .andExpect(jsonPath("$.despesas[1].valor").value("0.00"));
        long semImportar = criarOrcamento(conta, "2036-03");
        requisitar(get(ORCAMENTO, semImportar), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.despesas").isEmpty());
    }

    @Test
    void preservaOrcamentosQuandoUmTotalExcedeOLimiteDeDespesaFixa() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        long categoria = categoria(conta);
        long grupo = grupo(conta);
        previsao(conta, categoria, null, "Gasto dentro do limite", "10.00");
        previsao(conta, null, grupo, "Primeiro gasto", "99999999999999999.99");
        previsao(conta, null, grupo, "Gasto adicional", "0.01");

        requisitar(post(IMPORTAR_PREVISOES, orcamento), conta).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ORCAMENTO_IMPORTACAO_LIMITE_EXCEDIDO"));
        requisitar(get(ORCAMENTO, orcamento), conta).andExpect(status().isOk())
                .andExpect(jsonPath("$.despesas").isEmpty());
        requisitar(post(LISTA), conta, "{\"competencia\":\"2036-02\",\"importarGastosPrevistos\":true}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ORCAMENTO_IMPORTACAO_LIMITE_EXCEDIDO"));
        requisitar(get(LISTA), conta).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void exclusaoDaContaRemoveOrcamentoComEntradasEDespesas() throws Exception {
        var conta = entrar("ana@example.com");
        long orcamento = criarOrcamento(conta, "2036-01");
        long categoria = categoria(conta);
        requisitar(post(ENTRADAS, orcamento), conta, entrada(categoria, "500")).andExpect(status().isCreated());
        requisitar(post(DESPESAS, orcamento), conta, despesa(categoria, "FIXO", "\"valorInformado\":\"100\""))
                .andExpect(status().isCreated());
        long grupo = grupo(conta);
        requisitar(post(DESPESAS, orcamento), conta, despesaDoGrupo(grupo, "LISTA_VALORES", "\"itens\":[]"))
                .andExpect(status().isCreated());

        assertThat(jdbc.update("DELETE FROM usuarios WHERE id = ?", conta.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orcamentos_mensais WHERE id = ?", Long.class, orcamento))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orcamento_entradas WHERE orcamento_id = ?",
                Long.class, orcamento)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orcamento_despesas WHERE orcamento_id = ?",
                Long.class, orcamento)).isZero();
        requisitar(get(LISTA), conta).andExpect(status().isUnauthorized());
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

    private long categoria(Conta conta) {
        return categoria(conta, "Outros");
    }

    private long categoria(Conta conta, String nome) {
        return jdbc.queryForObject("INSERT INTO categorias (usuario_id, nome) VALUES (?, ?) RETURNING id",
                Long.class, conta.id(), nome);
    }

    private void lancarTransacao(Conta conta, long categoriaId, String data, String valor) {
        jdbc.update("""
                INSERT INTO transacoes (usuario_id, categoria_id, data, descricao, valor)
                VALUES (?, ?, ?, 'Lançamento', ?)
                """, conta.id(), categoriaId, LocalDate.parse(data), new BigDecimal(valor));
    }

    private long grupo(Conta conta) {
        return jdbc.queryForObject("INSERT INTO grupos_orcamentarios (usuario_id, nome) VALUES (?, 'Essenciais') RETURNING id",
                Long.class, conta.id());
    }

    private void previsao(Conta conta, Long categoriaId, Long grupoId, String descricao, String valor) {
        jdbc.update("""
                INSERT INTO previsoes_gastos (usuario_id, categoria_id, grupo_orcamentario_id, descricao, valor_estimado)
                VALUES (?, ?, ?, ?, ?)
                """, conta.id(), categoriaId, grupoId, descricao, new BigDecimal(valor));
    }

    private long criarOrcamento(Conta conta, String competencia) throws Exception {
        return idCriado(requisitar(post(LISTA), conta, "{\"competencia\":\"%s\"}".formatted(competencia))
                .andExpect(jsonPath("$.competencia").value(competencia)), LISTA);
    }

    private long idCriado(ResultActions resultado, String url) throws Exception {
        var resposta = resultado.andExpect(status().isCreated()).andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo("http://localhost" + url + "/" + id);
        return id.longValue();
    }

    private String entrada(long categoria, String valor) {
        return "{\"categoriaId\":%d,\"valor\":\"%s\"}".formatted(categoria, valor);
    }

    private String despesa(long categoria, String tipo, String campos) {
        return "{\"categoriaId\":%d,\"tipo\":\"%s\",%s}".formatted(categoria, tipo, campos);
    }

    private String despesaDoGrupo(long grupo, String tipo, String campos) {
        return "{\"grupoOrcamentarioId\":%d,\"tipo\":\"%s\",%s}".formatted(grupo, tipo, campos);
    }

    private String orcamentoUrl(long id) {
        return LISTA + "/" + id;
    }

    private ResultActions requisitar(MockHttpServletRequestBuilder requisicao, Conta conta, String json) throws Exception {
        return requisitar(requisicao.contentType(APPLICATION_JSON).content(json), conta);
    }

    private ResultActions requisitar(MockHttpServletRequestBuilder requisicao, Conta conta) throws Exception {
        return mvc.perform(requisicao.session(conta.sessao()).header(conta.csrf().cabecalho(), conta.csrf().token()));
    }

    private record Conta(Long id, MockHttpSession sessao, Csrf csrf) {
    }

    private record Csrf(String cabecalho, String token) {
    }
}
