ALTER TABLE orcamento_despesas
    ALTER COLUMN categoria_id DROP NOT NULL,
    ADD COLUMN grupo_orcamentario_id BIGINT,
    ADD CONSTRAINT fk_orcamento_despesas_grupo_usuario
        FOREIGN KEY (usuario_id, grupo_orcamentario_id) REFERENCES grupos_orcamentarios (usuario_id, id),
    ADD CONSTRAINT ck_orcamento_despesas_classificacao
        CHECK ((categoria_id IS NULL) <> (grupo_orcamentario_id IS NULL));

CREATE INDEX ix_orcamento_despesas_grupo
    ON orcamento_despesas (usuario_id, grupo_orcamentario_id)
    WHERE grupo_orcamentario_id IS NOT NULL;
