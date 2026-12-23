package br.com.financas.backend.usuario;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;

import org.springframework.http.HttpStatus;

class LimiteTentativasAcesso {

    private static final Duration JANELA_IP = Duration.ofMinutes(1);
    private static final Duration VALIDADE_FALHAS = Duration.ofMinutes(15);
    private static final int MAXIMO_CHAVES = 10_000;
    private static final int FALHAS_ANTES_DA_PAUSA = 5;
    private static final long[] PAUSAS_EM_SEGUNDOS = {30, 60, 120, 240, 300};

    private final Clock relogio;
    private final LinkedHashMap<Origem, Janela> origens = new LinkedHashMap<>(16, 0.75f, true);
    private final LinkedHashMap<String, EstadoLogin> logins = new LinkedHashMap<>(16, 0.75f, true);
    private Instant proximaLimpeza = Instant.MIN;

    LimiteTentativasAcesso(Clock relogio) {
        this.relogio = relogio;
    }

    synchronized void verificarCadastro(String ip) {
        verificarOrigem(ip, Operacao.CADASTRO, relogio.instant());
    }

    synchronized TentativaLogin iniciarLogin(String ip, String email) {
        Instant agora = relogio.instant();
        verificarOrigem(ip, Operacao.LOGIN, agora);

        String chave = normalizarEmail(email);
        var estado = logins.get(chave);
        if (estado == null || estado.expirado(agora)) {
            estado = new EstadoLogin(agora);
            guardar(logins, chave, estado);
        }
        if (estado.emAndamento) {
            throw new LimiteTentativasExcedidoException(1);
        }
        if (estado.bloqueadoAte.isAfter(agora)) {
            throw aguardarAte(agora, estado.bloqueadoAte);
        }
        estado.emAndamento = true;
        return new TentativaLogin(chave, estado);
    }

    synchronized void finalizarLogin(TentativaLogin tentativa, int status) {
        var estado = tentativa.estado();
        estado.emAndamento = false;
        if (logins.get(tentativa.chave()) != estado) return;

        if (status == HttpStatus.NO_CONTENT.value()) {
            logins.remove(tentativa.chave());
        } else if (status == HttpStatus.UNAUTHORIZED.value()) {
            Instant agora = relogio.instant();
            estado.expiraEm = agora.plus(VALIDADE_FALHAS);
            estado.falhas++;
            int indice = estado.falhas - FALHAS_ANTES_DA_PAUSA;
            if (indice >= 0) {
                long pausa = PAUSAS_EM_SEGUNDOS[Math.min(indice, PAUSAS_EM_SEGUNDOS.length - 1)];
                estado.bloqueadoAte = agora.plusSeconds(pausa);
            }
        }
    }

    private void verificarOrigem(String ip, Operacao operacao, Instant agora) {
        if (!proximaLimpeza.isAfter(agora)) {
            origens.values().removeIf(janela -> !janela.expiraEm.isAfter(agora));
            logins.values().removeIf(estado -> estado.expirado(agora));
            proximaLimpeza = agora.plus(JANELA_IP);
        }

        var origem = new Origem(ip, operacao);
        var janela = origens.get(origem);
        if (janela == null || !janela.expiraEm.isAfter(agora)) {
            janela = new Janela(agora.plus(JANELA_IP));
            guardar(origens, origem, janela);
        }
        if (janela.tentativas >= operacao.limitePorMinuto) {
            throw aguardarAte(agora, janela.expiraEm);
        }
        janela.tentativas++;
    }

    private static String normalizarEmail(String email) {
        if (email == null) return "";
        String normalizado = email.trim().strip().toLowerCase(Locale.ROOT);
        return normalizado.length() <= 254 ? normalizado : "";
    }

    private static LimiteTentativasExcedidoException aguardarAte(Instant agora, Instant fim) {
        Duration restante = Duration.between(agora, fim);
        return new LimiteTentativasExcedidoException(restante.getSeconds() + (restante.getNano() > 0 ? 1 : 0));
    }

    private static <K, V> void guardar(LinkedHashMap<K, V> mapa, K chave, V valor) {
        mapa.put(chave, valor);
        if (mapa.size() > MAXIMO_CHAVES) mapa.pollFirstEntry();
    }

    record TentativaLogin(String chave, EstadoLogin estado) {
    }

    private record Origem(String ip, Operacao operacao) {
    }

    private static class Janela {
        private final Instant expiraEm;
        private int tentativas;

        Janela(Instant expiraEm) {
            this.expiraEm = expiraEm;
        }
    }

    private static class EstadoLogin {
        private Instant expiraEm;
        private Instant bloqueadoAte = Instant.MIN;
        private int falhas;
        private boolean emAndamento;

        EstadoLogin(Instant agora) {
            this.expiraEm = agora.plus(VALIDADE_FALHAS);
        }

        boolean expirado(Instant agora) {
            return !emAndamento && !expiraEm.isAfter(agora);
        }
    }

    private enum Operacao {
        LOGIN(30), CADASTRO(10);

        private final int limitePorMinuto;

        Operacao(int limitePorMinuto) {
            this.limitePorMinuto = limitePorMinuto;
        }
    }
}
