package br.com.financas.backend.usuario;

import java.text.MessageFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ResourceBundle;

import br.com.financas.backend.BackendApplication;
import jakarta.validation.Validator;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

public final class ComandoConvites {

    private static final Locale IDIOMA = Locale.forLanguageTag("pt-BR");
    private static final ResourceBundle MENSAGENS = ResourceBundle.getBundle("messages", IDIOMA,
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss XXX", IDIOMA)
            .withZone(ZoneId.of("America/Sao_Paulo"));

    private ComandoConvites() {
    }

    public static int executar(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println(mensagem("convites.cli.uso"));
            return 0;
        }
        if (!argumentosValidos(args)) {
            System.err.println(mensagem("convites.cli.uso"));
            return 2;
        }

        try (var contexto = new SpringApplicationBuilder(BackendApplication.class).web(WebApplicationType.NONE)
                .bannerMode(Banner.Mode.OFF).logStartupInfo(false).run("--logging.level.root=WARN")) {
            var convites = contexto.getBean(ConviteCadastroService.class);
            if (args[0].equals("listar")) {
                listar(convites);
                return 0;
            }

            var validador = contexto.getBean(Validator.class);
            String email = args[2].strip();
            if (!validarEmail(validador, email)) return 2;

            var usuarios = contexto.getBean(UsuarioService.class);
            switch (args[0]) {
                case "criar" -> {
                    var convite = convites.criar(email);
                    System.out.println(mensagem("convites.cli.criado", email, convite.codigo(), data(convite.expiraEm())));
                }
                case "revogar" -> {
                    if (!convites.revogar(email)) {
                        System.err.println(mensagem("convites.cli.semPendente"));
                        return 1;
                    }
                    System.out.println(mensagem("convites.cli.revogado"));
                }
                case "desativar" -> {
                    usuarios.desativar(email);
                    System.out.println(mensagem("convites.cli.usuarioDesativado"));
                }
                case "alterar-email" -> {
                    String novoEmail = args[4].strip();
                    if (!validarEmail(validador, novoEmail)) return 2;
                    usuarios.alterarEmailAdministrativamente(email, novoEmail);
                    System.out.println(mensagem("convites.cli.emailAlterado"));
                }
                default -> throw new IllegalArgumentException();
            }
            return 0;
        } catch (EmailUsuarioDuplicadoException exception) {
            System.err.println(mensagem("usuario.emailDuplicado.detalhe"));
        } catch (UsuarioNaoEncontradoException exception) {
            System.err.println(mensagem("usuario.naoEncontrado.detalhe"));
        } catch (RuntimeException exception) {
            System.err.println(mensagem("convites.cli.falha"));
        }
        return 1;
    }

    private static boolean argumentosValidos(String[] args) {
        if (args.length == 0) return false;
        return switch (args[0]) {
            case "listar" -> args.length == 1;
            case "criar", "revogar", "desativar" -> args.length == 3 && args[1].equals("--email");
            case "alterar-email" -> args.length == 5 && args[1].equals("--email") && args[3].equals("--novo-email");
            default -> false;
        };
    }

    private static boolean validarEmail(Validator validador, String email) {
        var erros = validador.validateValue(CriarUsuarioRequest.class, "email", email);
        if (erros.isEmpty()) return true;
        erros.forEach(erro -> System.err.println(erro.getMessage()));
        return false;
    }

    private static void listar(ConviteCadastroService convites) {
        var lista = convites.listar();
        if (lista.isEmpty()) {
            System.out.println(mensagem("convites.cli.listaVazia"));
            return;
        }
        System.out.println(mensagem("convites.cli.cabecalho"));
        lista.forEach(convite -> System.out.printf("%s\t%s\t%s%n", convite.email(),
                mensagem("convites.cli.situacao." + convite.situacao()), data(convite.expiraEm())));
    }

    private static String data(Instant instant) {
        return FORMATO_DATA.format(instant);
    }

    private static String mensagem(String chave, Object... argumentos) {
        return new MessageFormat(MENSAGENS.getString(chave), IDIOMA).format(argumentos);
    }
}
