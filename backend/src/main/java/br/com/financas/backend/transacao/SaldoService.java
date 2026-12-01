package br.com.financas.backend.transacao;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional(readOnly = true)
public class SaldoService {

    private static final Logger log = LoggerFactory.getLogger(SaldoService.class);

    private final SaldoInicialRepository saldosIniciais;
    private final TransacaoRepository transacoes;

    public SaldoService(SaldoInicialRepository saldosIniciais, TransacaoRepository transacoes) {
        this.saldosIniciais = saldosIniciais;
        this.transacoes = transacoes;
    }

    public BigDecimal calcular(Long usuarioId, LocalDate data) {
        var inicial = saldosIniciais.findById(usuarioId).map(SaldoInicial::getValor).orElse(BigDecimal.ZERO);
        var movimentos = transacoes.somarAteData(usuarioId, data).orElse(BigDecimal.ZERO);
        return inicial.add(movimentos);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BigDecimal buscarAtual(Long usuarioId) {
        return calcular(usuarioId, DataSaldo.hoje());
    }

    @Transactional
    public void atualizarAtual(Long usuarioId, BigDecimal valor) {
        try {
            saldosIniciais.ajustarAoSaldoAtual(usuarioId, DataSaldo.hoje(), valor);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao
                    && "fk_saldos_iniciais_usuario".equals(violacao.getConstraintName())) {
                throw new CredentialsExpiredException(null);
            }
            throw exception;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue("usuarioId", usuarioId).log("Saldo atual ajustado");
            }
        });
    }
}
