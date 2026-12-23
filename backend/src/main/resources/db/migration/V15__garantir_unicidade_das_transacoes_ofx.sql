CREATE UNIQUE INDEX uk_transacoes_identificadores_ofx
    ON transacoes (usuario_id, conta_origem_id, codigo_transacao)
    WHERE conta_origem_id IS NOT NULL AND codigo_transacao IS NOT NULL;
