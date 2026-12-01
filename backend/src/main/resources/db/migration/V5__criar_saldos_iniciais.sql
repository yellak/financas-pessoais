CREATE TABLE saldos_iniciais (
    usuario_id BIGINT PRIMARY KEY,
    valor NUMERIC(19, 2) NOT NULL,
    CONSTRAINT fk_saldos_iniciais_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT ck_saldos_iniciais_valor CHECK (valor <> 'NaN'::numeric)
);
