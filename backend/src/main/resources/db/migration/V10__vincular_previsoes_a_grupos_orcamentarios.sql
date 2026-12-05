ALTER TABLE previsoes_gastos
    ALTER COLUMN categoria_id DROP NOT NULL,
    ADD COLUMN grupo_orcamentario_id BIGINT,
    ADD CONSTRAINT fk_previsoes_gastos_grupo_usuario
        FOREIGN KEY (usuario_id, grupo_orcamentario_id) REFERENCES grupos_orcamentarios (usuario_id, id),
    ADD CONSTRAINT ck_previsoes_gastos_classificacao
        CHECK ((categoria_id IS NULL) <> (grupo_orcamentario_id IS NULL));

CREATE INDEX ix_previsoes_gastos_usuario_grupo
    ON previsoes_gastos (usuario_id, grupo_orcamentario_id)
    WHERE grupo_orcamentario_id IS NOT NULL;
