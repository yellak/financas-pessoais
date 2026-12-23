package br.com.financas.backend.usuario;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class ConviteCadastroService {

    private static final Duration VALIDADE = Duration.ofHours(24);
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final ConviteCadastroRepository convites;
    private final UsuarioRepository usuarios;

    ConviteCadastroService(ConviteCadastroRepository convites, UsuarioRepository usuarios) {
        this.convites = convites;
        this.usuarios = usuarios;
    }

    @Transactional
    public ConviteEmitido criar(String email) {
        byte[] dados = new byte[24];
        ALEATORIO.nextBytes(dados);
        String codigo = Base64.getUrlEncoder().withoutPadding().encodeToString(dados);
        Instant agora = Instant.now();
        Instant expiracao = agora.plus(VALIDADE);
        convites.emitir(email, hash(codigo), agora, expiracao);
        if (usuarios.buscarPorEmail(email).isPresent()) {
            throw new EmailUsuarioDuplicadoException();
        }
        return new ConviteEmitido(codigo, expiracao);
    }

    public List<ConviteListagem> listar() {
        Instant agora = Instant.now();
        return convites.listarPorEmail().stream()
                .map(convite -> new ConviteListagem(convite.getEmail(), convite.situacao(agora), convite.getExpiraEm()))
                .toList();
    }

    @Transactional
    public boolean revogar(String email) {
        return convites.buscarParaAlterar(email).map(convite -> convite.revogar(Instant.now())).orElse(false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void usar(String email, String codigo) {
        var convite = convites.buscarParaAlterar(email).orElseThrow(ConviteCadastroInvalidoException::new);
        Instant agora = Instant.now();
        if (!convite.aceita(hash(codigo), agora)) {
            throw new ConviteCadastroInvalidoException();
        }
        convite.usar(agora);
    }

    private byte[] hash(String codigo) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(codigo.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    record ConviteEmitido(String codigo, Instant expiraEm) {
        @Override
        public String toString() {
            return "ConviteEmitido";
        }
    }

    record ConviteListagem(String email, ConviteCadastro.Situacao situacao, Instant expiraEm) {
    }
}
