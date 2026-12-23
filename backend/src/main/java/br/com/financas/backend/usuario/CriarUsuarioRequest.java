package br.com.financas.backend.usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CriarUsuarioRequest(
        @NotBlank(message = "{usuario.email.obrigatorio}")
        @Email(regexp = "[^:]+", message = "{usuario.email.invalido}")
        @Size(max = 254, message = "{usuario.email.tamanho}")
        String email,
        @NotBlank(message = "{usuario.senha.obrigatoria}")
        @Size(min = PoliticaSenha.TAMANHO_MINIMO, max = PoliticaSenha.TAMANHO_MAXIMO, message = "{usuario.senha.tamanho}")
        @Pattern(regexp = PoliticaSenha.FORMATO, message = "{usuario.senha.formato}")
        String senha,
        @NotBlank(message = "{usuario.convite.obrigatorio}")
        @Pattern(regexp = "[A-Za-z0-9_-]{32}", message = "{usuario.convite.formato}")
        String codigoConvite) {

    public CriarUsuarioRequest {
        email = email == null ? null : email.strip();
        codigoConvite = codigoConvite == null ? null : codigoConvite.strip();
    }

    @Override
    public String toString() {
        return "CriarUsuarioRequest";
    }
}
