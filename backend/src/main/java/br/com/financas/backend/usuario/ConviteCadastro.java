package br.com.financas.backend.usuario;

import java.security.MessageDigest;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "convites_cadastro")
class ConviteCadastro {

    @Id
    private Long id;

    @Column(nullable = false, columnDefinition = "text")
    private String email;

    @Column(name = "codigo_hash")
    private byte[] codigoHash;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "usado_em")
    private Instant usadoEm;

    @Column(name = "revogado_em")
    private Instant revogadoEm;

    protected ConviteCadastro() {
    }

    boolean aceita(byte[] hash, Instant agora) {
        return situacao(agora) == Situacao.PENDENTE && MessageDigest.isEqual(codigoHash, hash);
    }

    void usar(Instant agora) {
        usadoEm = agora;
        codigoHash = null;
    }

    boolean revogar(Instant agora) {
        if (situacao(agora) != Situacao.PENDENTE) {
            return false;
        }
        revogadoEm = agora;
        codigoHash = null;
        return true;
    }

    Situacao situacao(Instant agora) {
        if (usadoEm != null) return Situacao.USADO;
        if (revogadoEm != null) return Situacao.REVOGADO;
        return expiraEm.isAfter(agora) ? Situacao.PENDENTE : Situacao.EXPIRADO;
    }

    String getEmail() {
        return email;
    }

    Instant getExpiraEm() {
        return expiraEm;
    }

    enum Situacao {
        PENDENTE, USADO, REVOGADO, EXPIRADO
    }
}
