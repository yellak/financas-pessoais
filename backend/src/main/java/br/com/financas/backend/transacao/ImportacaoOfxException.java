package br.com.financas.backend.transacao;

public class ImportacaoOfxException extends RuntimeException {

    public enum Motivo {
        ARQUIVO_INVALIDO, MUITOS_LANCAMENTOS, MOEDA_INCOMPATIVEL, CORRECAO_INCOMPATIVEL,
        REVISAO_INDISPONIVEL, LOTE_INCOMPLETO, REMOCOES_INVALIDAS
    }

    private final Motivo motivo;

    ImportacaoOfxException(Motivo motivo) {
        this.motivo = motivo;
    }

    public Motivo getMotivo() {
        return motivo;
    }
}
