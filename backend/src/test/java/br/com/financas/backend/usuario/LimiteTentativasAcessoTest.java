package br.com.financas.backend.usuario;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

class LimiteTentativasAcessoTest {

    private final Clock relogio = mock(Clock.class);
    private final LimiteTentativasAcesso limites = new LimiteTentativasAcesso(relogio);
    private Instant agora = Instant.parse("2026-01-01T00:00:00Z");

    LimiteTentativasAcessoTest() {
        when(relogio.instant()).thenAnswer(chamada -> agora);
    }

    @Test
    void liberaAOrigemNaProximaJanelaEMantemCadastroSeparadoDoLogin() {
        String ip = "192.0.2.1";
        for (int tentativa = 0; tentativa < 30; tentativa++) {
            limites.finalizarLogin(limites.iniciarLogin(ip, "ana@example.com"), NO_CONTENT.value());
        }
        assertThat(esperaAoEntrar(ip, "ana@example.com")).isEqualTo(60);
        limites.verificarCadastro(ip);
        avancar(Duration.ofMillis(59_500));
        assertThat(esperaAoEntrar(ip, "ana@example.com")).isEqualTo(1);
        avancar(Duration.ofMillis(500));
        limites.finalizarLogin(limites.iniciarLogin(ip, "ana@example.com"), NO_CONTENT.value());
    }

    @Test
    void aumentaAPausaComNovasFalhasESucessoLimpaOPassadoDaConta() {
        String ip = "192.0.2.1";
        String email = "ana@example.com";
        for (int tentativa = 0; tentativa < 5; tentativa++) falharLogin(ip, email);
        assertThat(esperaAoEntrar(ip, " ANA@example.com ")).isEqualTo(30);
        avancar(Duration.ofSeconds(10));
        assertThat(esperaAoEntrar(ip, email)).isEqualTo(20);
        avancar(Duration.ofSeconds(20));
        falharLogin(ip, email);
        assertThat(esperaAoEntrar(ip, email)).isEqualTo(60);
        avancar(Duration.ofSeconds(60));
        limites.finalizarLogin(limites.iniciarLogin(ip, email), NO_CONTENT.value());
        for (int tentativa = 0; tentativa < 4; tentativa++) falharLogin(ip, email);
        limites.finalizarLogin(limites.iniciarLogin(ip, email), NO_CONTENT.value());
    }

    @Test
    void descartaFalhasAntigasEProtegeEnquantoHaUmLoginEmAndamento() {
        String ip = "192.0.2.1";
        String email = "ana@example.com";
        for (int tentativa = 0; tentativa < 4; tentativa++) falharLogin(ip, email);
        avancar(Duration.ofMinutes(15));
        falharLogin(ip, email);
        var tentativa = limites.iniciarLogin(ip, email);
        assertThat(esperaAoEntrar("192.0.2.2", email)).isEqualTo(1);
        limites.finalizarLogin(tentativa, NO_CONTENT.value());
        limites.finalizarLogin(limites.iniciarLogin(ip, email), NO_CONTENT.value());
    }

    private void falharLogin(String ip, String email) {
        limites.finalizarLogin(limites.iniciarLogin(ip, email), UNAUTHORIZED.value());
    }

    private long esperaAoEntrar(String ip, String email) {
        var exception = catchThrowableOfType(LimiteTentativasExcedidoException.class,
                () -> limites.iniciarLogin(ip, email));
        assertThat(exception).isNotNull();
        return exception.getSegundos();
    }

    private void avancar(Duration intervalo) {
        agora = agora.plus(intervalo);
    }
}
