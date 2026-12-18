package br.com.financas.backend.usuario;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class UsuarioIntegrationTest {

    private static final String SENHA = "Senha+17";
    private static final String CODIGO_DESCONHECIDO = "A".repeat(32);
    private static final AtomicInteger ENDERECOS = new AtomicInteger();

    private final String ipDoTeste = "192.0.2." + ENDERECOS.incrementAndGet();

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

    @Autowired
    private ConviteCadastroService convites;

    @Autowired
    private UsuarioService usuarios;

    @BeforeEach
    void limpar() {
        jdbc.update("DELETE FROM usuarios");
        jdbc.update("DELETE FROM convites_cadastro");
    }

    @Test
    void salvaSomenteOHashERestringeATrocaDeEmailAoAdministrador() throws Exception {
        Long id = criar("  Ana@example.com  ");
        String hash = jdbc.queryForObject("SELECT senha_hash FROM usuarios WHERE id = ?", String.class, id);
        assertThat(hash).startsWith("$argon2id$");
        assertThat(senhas.matches(SENHA, hash)).isTrue();

        var sessao = entrar("ana@EXAMPLE.COM");
        mvc.perform(get("/api/sessao").session(sessao))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("Ana@example.com"));

        var conviteNovoEmail = convites.criar("novo@example.com");
        usuarios.alterarEmailAdministrativamente("ANA@example.com", "novo@example.com");
        cadastrar("novo@example.com", SENHA, conviteNovoEmail.codigo()).andExpect(status().isForbidden());
        iniciarLogin("ANA@example.com").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/sessao").session(entrar("novo@example.com")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("novo@example.com"));
        assertThat(jdbc.queryForObject("SELECT senha_hash FROM usuarios WHERE id = ?", String.class, id)).isEqualTo(hash);
    }

    @Test
    void recusaRotasAntigasEOutrosCaminhosDaApiMesmoComCredenciais() throws Exception {
        Long id = criar("ana@example.com");
        var sessao = entrar("ana@example.com");

        mvc.perform(get("/api/usuarios/{id}", id).with(httpBasic("ana@example.com", SENHA)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("ACESSO_NEGADO"))
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
        mvc.perform(get("/api/usuarios/{id}", id).session(sessao)).andExpect(status().isForbidden());
        mvc.perform(get("/api/usuarios/csrf").session(sessao)).andExpect(status().isForbidden());
        mvc.perform(put("/api/usuarios/{id}", id).session(sessao).with(csrf())
                .contentType(APPLICATION_JSON).content("{\"email\":\"outro@example.com\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/usuarios/{id}", id).session(sessao).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/rota-sem-regra")).andExpect(status().isForbidden());
        mvc.perform(get("/api/rota-sem-regra").session(sessao)).andExpect(status().isForbidden());
        mvc.perform(get("/api/sessao/rota-sem-regra").session(sessao)).andExpect(status().isForbidden());
        mvc.perform(get("/api/categorias").with(httpBasic("ana@example.com", SENHA)))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT email FROM usuarios WHERE id = ?", String.class, id))
                .isEqualTo("ana@example.com");
    }

    @Test
    void validaCadastroEGaranteUnicidadeDoEmailNoBanco() throws Exception {
        criar("ana@example.com");
        criar("bia@example.com");
        assertThatThrownBy(() -> convites.criar("ANA@example.com")).isInstanceOf(EmailUsuarioDuplicadoException.class);
        assertThatThrownBy(() -> usuarios.alterarEmailAdministrativamente("bia@example.com", "ANA@example.com"))
                .isInstanceOf(EmailUsuarioDuplicadoException.class);
        cadastrar("inválido", "Senha+1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.email").exists())
                .andExpect(jsonPath("$.erros.senha").value("A senha deve ter entre 8 e 128 caracteres."));

        assertThatThrownBy(() -> jdbc.update("INSERT INTO usuarios (email, senha_hash) VALUES (?, ?)",
                "ANA@example.com", "hash-de-teste"))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageNotContaining("ANA@example.com");
    }

    @Test
    void exigeConviteValidoVinculadoAoEmailEConsomeSoUmaVez() throws Exception {
        mvc.perform(post("/api/usuarios").with(origem(ipDoTeste)).contentType(APPLICATION_JSON)
                        .content("{\"email\":\"ana@example.com\",\"senha\":\"Senha+17\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros.codigoConvite").exists());
        cadastrar("ana@example.com", SENHA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CONVITE_CADASTRO_INVALIDO"));

        var primeiro = convites.criar("ana@example.com");
        var atual = convites.criar("ANA@example.com");
        assertThat(primeiro.codigo()).isNotEqualTo(atual.codigo());
        assertThat(convites.listar()).singleElement().satisfies(convite -> {
            assertThat(convite.situacao()).isEqualTo(ConviteCadastro.Situacao.PENDENTE);
            assertThat(Duration.between(Instant.now(), convite.expiraEm()))
                    .isBetween(Duration.ofHours(23), Duration.ofHours(24));
        });
        assertThat(jdbc.queryForObject("SELECT octet_length(codigo_hash) FROM convites_cadastro", Integer.class))
                .isEqualTo(32);
        cadastrar("ana@example.com", SENHA, primeiro.codigo()).andExpect(status().isForbidden());
        cadastrar("outra@example.com", SENHA, atual.codigo()).andExpect(status().isForbidden());
        cadastrar("ana@example.com", SENHA, atual.codigo()).andExpect(status().isCreated());
        cadastrar("ANA@example.com", SENHA, atual.codigo()).andExpect(status().isForbidden());
        assertThat(convites.listar()).singleElement()
                .satisfies(convite -> assertThat(convite.situacao()).isEqualTo(ConviteCadastro.Situacao.USADO));
        assertThat(jdbc.queryForObject("SELECT codigo_hash IS NULL FROM convites_cadastro", Boolean.class)).isTrue();
    }

    @Test
    void bloqueiaConvitesRevogadosEExpirados() throws Exception {
        var revogado = convites.criar("ana@example.com");
        assertThat(convites.revogar("ANA@example.com")).isTrue();
        assertThat(convites.revogar("ANA@example.com")).isFalse();
        cadastrar("ana@example.com", SENHA, revogado.codigo()).andExpect(status().isForbidden());

        var expirado = convites.criar("bia@example.com");
        jdbc.update("""
                UPDATE convites_cadastro SET emitido_em = NOW() - INTERVAL '25 hours', expira_em = NOW() - INTERVAL '1 hour'
                WHERE email = 'bia@example.com'
                """);
        cadastrar("bia@example.com", SENHA, expirado.codigo()).andExpect(status().isForbidden());
        assertThat(convites.listar()).extracting(ConviteCadastroService.ConviteListagem::situacao)
                .containsExactly(ConviteCadastro.Situacao.REVOGADO, ConviteCadastro.Situacao.EXPIRADO);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios", Long.class)).isZero();
    }

    @Test
    void permiteUmUnicoCadastroComRequisicoesConcorrentes() throws Exception {
        String codigo = convites.criar("ana@example.com").codigo();
        Callable<Integer> cadastrar = () -> cadastrar("ana@example.com", SENHA, codigo)
                .andReturn().getResponse().getStatus();
        try (var tarefas = Executors.newFixedThreadPool(2)) {
            var respostas = tarefas.invokeAll(List.of(cadastrar, cadastrar));
            assertThat(List.of(respostas.get(0).get(), respostas.get(1).get())).containsExactlyInAnyOrder(201, 403);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios", Long.class)).isEqualTo(1);
    }

    @Test
    void emiteEListaConvitesPeloComandoAdministrativo(@TempDir Path temporario) throws Exception {
        String emitido = executarComando(temporario.resolve("emissao.txt"), "criar", "--email", "cli@example.com");
        String codigo = emitido.lines().filter(linha -> linha.startsWith("Código do convite: "))
                .findFirst().orElseThrow().substring("Código do convite: ".length());
        assertThat(codigo).matches("[A-Za-z0-9_-]{32}");
        String lista = executarComando(temporario.resolve("lista.txt"), "listar");
        assertThat(lista).contains("cli@example.com\tPendente\t").doesNotContain(codigo);
        cadastrar("cli@example.com", SENHA, codigo).andExpect(status().isCreated());
    }

    @Test
    void permiteLoginEmContaExistenteEEncerraAsSessoesAposDesativar() throws Exception {
        String email = "ana@example.com";
        Long id = jdbc.queryForObject("INSERT INTO usuarios (email, senha_hash) VALUES (?, ?) RETURNING id",
                Long.class, email, senhas.encode(SENHA));
        var sessao = entrar(email);
        var outraSessao = entrar(email);
        mvc.perform(get("/api/sessao").session(sessao)).andExpect(status().isOk());
        mvc.perform(get("/api/categorias").session(outraSessao)).andExpect(status().isOk());

        usuarios.desativar("ANA@example.com");

        mvc.perform(get("/api/sessao").session(sessao)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/categorias").session(outraSessao)).andExpect(status().isUnauthorized());
        assertThat(sessao.isInvalid()).isTrue();
        assertThat(outraSessao.isInvalid()).isTrue();
        iniciarLogin(email).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT ativo FROM usuarios WHERE id = ?", Boolean.class, id)).isFalse();
    }

    @Test
    void iniciaMantemEEncerraSessaoComProtecaoCsrf() throws Exception {
        Long id = criar("ana@example.com");
        mvc.perform(get("/api/sessao")).andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
        mvc.perform(post("/api/sessao").contentType(APPLICATION_FORM_URLENCODED))
                .andExpect(status().isForbidden());

        var respostaCsrf = mvc.perform(get("/api/sessao/csrf")).andExpect(status().isOk()).andReturn();
        var sessao = (MockHttpSession) respostaCsrf.getRequest().getSession(false);
        String idAnonimo = sessao.getId();
        String cabecalho = JsonPath.read(respostaCsrf.getResponse().getContentAsString(), "$.headerName");
        String token = JsonPath.read(respostaCsrf.getResponse().getContentAsString(), "$.token");

        mvc.perform(post("/api/sessao").session(sessao).header(cabecalho, token)
                        .contentType(APPLICATION_FORM_URLENCODED).param("email", "ana@example.com")
                        .param("senha", "credencial incorreta"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("AUTENTICACAO_NECESSARIA"));
        mvc.perform(get("/api/sessao").session(sessao)).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/sessao").session(sessao).header(cabecalho, token)
                        .contentType(APPLICATION_FORM_URLENCODED).param("email", "ANA@example.com").param("senha", SENHA)
                        .with(requisicao -> {
                            requisicao.setRequestedSessionId(idAnonimo);
                            requisicao.setRequestedSessionIdValid(true);
                            return requisicao;
                        }))
                .andExpect(status().isNoContent());
        assertThat(sessao.getId()).isNotEqualTo(idAnonimo);
        mvc.perform(get("/api/sessao").session(sessao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.senhaHash").doesNotExist());

        mvc.perform(delete("/api/sessao").session(sessao).header(cabecalho, token))
                .andExpect(status().isForbidden());
        var novoCsrf = mvc.perform(get("/api/sessao/csrf").session(sessao)).andExpect(status().isOk()).andReturn();
        String novoToken = JsonPath.read(novoCsrf.getResponse().getContentAsString(), "$.token");
        mvc.perform(delete("/api/sessao").session(sessao).header(cabecalho, novoToken))
                .andExpect(status().isNoContent());
        assertThat(sessao.isInvalid()).isTrue();
        mvc.perform(get("/api/sessao")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"senha minúscula 1!", "Senha sem número!", "Senha sem símbolo 1"})
    void confirmaFormatoDaSenhaNoCadastro(String senhaInvalida) throws Exception {
        String mensagem = "A senha deve incluir pelo menos uma letra maiúscula, um número e um símbolo.";
        cadastrar("ana@example.com", senhaInvalida).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.senha").value(mensagem));
    }

    @Test
    void limitaCadastroPorIpMesmoComCabecalhoEncaminhadoEPermiteOutraOrigem() throws Exception {
        for (int indice = 0; indice < 10; indice++) {
            cadastrar("ana@example.com", SENHA).andExpect(status().isForbidden());
        }
        var convite = convites.criar("ana@example.com");
        mvc.perform(post("/api/usuarios").header("X-Forwarded-For", "203.0.113.5")
                        .with(origem(ipDoTeste)).contentType(APPLICATION_JSON)
                        .content(jsonCadastro("ana@example.com", SENHA, convite.codigo())))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.codigo").value("LIMITE_TENTATIVAS_EXCEDIDO"))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("[1-9][0-9]*")))
                .andExpect(jsonPath("$.detail").value(matchesPattern("Aguarde .+ e tente novamente\\.")));
        mvc.perform(post("/api/usuarios").with(origem("203.0.113.6")).contentType(APPLICATION_JSON)
                        .content(jsonCadastro("ana@example.com", SENHA, convite.codigo())))
                .andExpect(status().isCreated());
    }

    @Test
    void limitaLoginPelaContaMesmoComVariacoesDeEmailEIp() throws Exception {
        criar("limite@example.com");
        criar("bia@example.com");
        for (int indice = 1; indice <= 5; indice++) {
            iniciarLogin("LIMITE@example.com", "senha incorreta", "198.51.100." + indice)
                    .andExpect(status().isUnauthorized());
        }

        iniciarLogin("limite@example.com", SENHA, "198.51.100.6")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("LIMITE_TENTATIVAS_EXCEDIDO"))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("[1-9][0-9]*")));
        iniciarLogin("bia@example.com", SENHA, "198.51.100.6").andExpect(status().isNoContent());
    }

    private Long criar(String email) throws Exception {
        var convite = convites.criar(email.strip());
        var resposta = cadastrar(email, SENHA, convite.codigo()).andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.criadoEm").exists())
                .andExpect(jsonPath("$.senha").doesNotExist()).andExpect(jsonPath("$.senhaHash").doesNotExist())
                .andReturn().getResponse();
        Number id = JsonPath.read(resposta.getContentAsString(), "$.id");
        assertThat(resposta.getHeader(HttpHeaders.LOCATION)).endsWith("/api/usuarios/" + id);
        return id.longValue();
    }

    private ResultActions cadastrar(String email, String senha) throws Exception {
        return cadastrar(email, senha, CODIGO_DESCONHECIDO);
    }

    private ResultActions cadastrar(String email, String senha, String convite) throws Exception {
        return mvc.perform(post("/api/usuarios").with(origem(ipDoTeste)).contentType(APPLICATION_JSON)
                .content(jsonCadastro(email, senha, convite)));
    }

    private String executarComando(Path arquivoSaida, String... argumentos) throws Exception {
        var processo = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "br.com.financas.backend.BackendApplication", "convites");
        processo.command().addAll(List.of(argumentos));
        processo.environment().put("SPRING_CONFIG_IMPORT", "");
        processo.environment().put("SPRING_DATASOURCE_URL", POSTGRES.getJdbcUrl());
        processo.environment().put("SPRING_DATASOURCE_USERNAME", POSTGRES.getUsername());
        processo.environment().put("SPRING_DATASOURCE_PASSWORD", POSTGRES.getPassword());
        var comando = processo.redirectErrorStream(true).redirectOutput(arquivoSaida.toFile()).start();
        try {
            assertThat(comando.waitFor(40, TimeUnit.SECONDS)).isTrue();
            String saida = Files.readString(arquivoSaida);
            assertThat(comando.exitValue()).as("Saída do comando: %s", saida).isZero();
            return saida;
        } finally {
            comando.destroyForcibly();
        }
    }

    private MockHttpSession entrar(String email) throws Exception {
        return (MockHttpSession) iniciarLogin(email).andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions iniciarLogin(String email) throws Exception {
        return iniciarLogin(email, SENHA, ipDoTeste);
    }

    private ResultActions iniciarLogin(String email, String senha, String ip) throws Exception {
        var resposta = mvc.perform(get("/api/sessao/csrf")).andExpect(status().isOk()).andReturn();
        var sessao = (MockHttpSession) resposta.getRequest().getSession(false);
        String json = resposta.getResponse().getContentAsString();
        return mvc.perform(post("/api/sessao").session(sessao)
                .header(JsonPath.<String>read(json, "$.headerName"), JsonPath.<String>read(json, "$.token"))
                .with(origem(ip)).contentType(APPLICATION_FORM_URLENCODED).param("email", email).param("senha", senha));
    }

    private String jsonCadastro(String email, String senha, String convite) {
        return "{\"email\":\"%s\",\"senha\":\"%s\",\"codigoConvite\":\"%s\"}".formatted(email, senha, convite);
    }

    private RequestPostProcessor origem(String ip) {
        return requisicao -> {
            requisicao.setRemoteAddr(ip);
            return requisicao;
        };
    }
}
