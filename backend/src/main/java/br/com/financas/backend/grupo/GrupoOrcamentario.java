package br.com.financas.backend.grupo;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import br.com.financas.backend.categoria.Categoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

@Entity
@Table(name = "grupos_orcamentarios")
public class GrupoOrcamentario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 100)
    private String nome;

    @ManyToMany
    @JoinTable(name = "grupo_orcamentario_categorias",
            joinColumns = {
                @JoinColumn(name = "usuario_id", referencedColumnName = "usuario_id"),
                @JoinColumn(name = "grupo_id", referencedColumnName = "id")
            },
            inverseJoinColumns = @JoinColumn(name = "categoria_id"))
    private Set<Categoria> categorias = new HashSet<>();

    protected GrupoOrcamentario() {
    }

    GrupoOrcamentario(Long usuarioId, String nome, Collection<Categoria> categorias) {
        this.usuarioId = usuarioId;
        atualizar(nome, categorias);
    }

    void atualizar(String nome, Collection<Categoria> categorias) {
        this.nome = nome;
        this.categorias.clear();
        this.categorias.addAll(categorias);
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    Set<Categoria> getCategorias() {
        return categorias;
    }
}
