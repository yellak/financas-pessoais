package br.com.financas.backend.distribuicao;

import java.math.BigDecimal;
import java.math.RoundingMode;

import br.com.financas.backend.usuario.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional(readOnly = true)
public class DistribuicaoValorService {

    private static final Logger log = LoggerFactory.getLogger(DistribuicaoValorService.class);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final DistribuicaoValorRepository distribuicoes;
    private final DistribuicaoGastoRepository gastos;
    private final UsuarioRepository usuarios;

    public DistribuicaoValorService(DistribuicaoValorRepository distribuicoes, DistribuicaoGastoRepository gastos,
            UsuarioRepository usuarios) {
        this.distribuicoes = distribuicoes;
        this.gastos = gastos;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DistribuicaoValorResponse consultar(Long usuarioId) {
        var distribuicao = distribuicoes.findById(usuarioId).orElseGet(() -> new DistribuicaoValor(usuarioId));
        return resumo(usuarioId, distribuicao);
    }

    @Transactional
    public DistribuicaoValorResponse atualizar(Long usuarioId, DistribuicaoValorRequest request) {
        bloquearConta(usuarioId);
        var distribuicao = distribuicoes.findById(usuarioId).orElseGet(() -> new DistribuicaoValor(usuarioId));
        distribuicao.atualizar(request);
        var salva = distribuicoes.save(distribuicao);
        registrarAposCommit("Configuração da distribuição de valor salva", "usuarioId", usuarioId);
        return resumo(usuarioId, salva);
    }

    public DistribuicaoGastoResponse buscarGasto(Long usuarioId, Long id) {
        return DistribuicaoGastoResponse.de(encontrarGasto(usuarioId, id));
    }

    @Transactional
    public DistribuicaoGastoResponse criarGasto(Long usuarioId, DistribuicaoGastoRequest request) {
        bloquearConta(usuarioId);
        if (!distribuicoes.existsById(usuarioId)) {
            distribuicoes.saveAndFlush(new DistribuicaoValor(usuarioId));
        }
        var gasto = gastos.save(new DistribuicaoGasto(usuarioId, request));
        registrarAposCommit("Gasto da distribuição criado", "gastoId", gasto.getId());
        return DistribuicaoGastoResponse.de(gasto);
    }

    @Transactional
    public DistribuicaoGastoResponse atualizarGasto(Long usuarioId, Long id, DistribuicaoGastoRequest request) {
        bloquearConta(usuarioId);
        var gasto = encontrarGasto(usuarioId, id);
        gasto.atualizar(request);
        registrarAposCommit("Gasto da distribuição atualizado", "gastoId", id);
        return DistribuicaoGastoResponse.de(gasto);
    }

    @Transactional
    public void excluirGasto(Long usuarioId, Long id) {
        bloquearConta(usuarioId);
        if (gastos.excluirPorIdEUsuario(id, usuarioId) == 0) {
            throw new DistribuicaoGastoNaoEncontradoException(id);
        }
        registrarAposCommit("Gasto da distribuição excluído", "gastoId", id);
    }

    @Transactional
    public void zerarTudo(Long usuarioId) {
        bloquearConta(usuarioId);
        int configuracoesAlteradas = distribuicoes.zerarConfiguracao(usuarioId);
        int gastosAlterados = gastos.zerarValores(usuarioId);
        if (configuracoesAlteradas > 0 || gastosAlterados > 0) {
            registrarAposCommit("Distribuição de valor zerada", "gastosAlterados", gastosAlterados);
        }
    }

    private DistribuicaoValorResponse resumo(Long usuarioId, DistribuicaoValor distribuicao) {
        var itens = gastos.findAllByUsuarioIdOrderByIdAsc(usuarioId);
        var totalGastos = itens.stream().map(DistribuicaoGasto::getValor).reduce(ZERO, BigDecimal::add);
        var valorDistribuir = distribuicao.getValorDistribuir();
        var considerarDizimo = distribuicao.isConsiderarDizimo();
        var dizimo = considerarDizimo ? valorDistribuir.movePointLeft(1).setScale(2, RoundingMode.HALF_UP) : ZERO;
        var restante = valorDistribuir.subtract(totalGastos).subtract(dizimo);
        return new DistribuicaoValorResponse(valorDistribuir.toPlainString(), considerarDizimo, dizimo.toPlainString(),
                totalGastos.toPlainString(), restante.toPlainString(), itens.stream().map(DistribuicaoGastoResponse::de).toList());
    }

    private DistribuicaoGasto encontrarGasto(Long usuarioId, Long id) {
        return gastos.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new DistribuicaoGastoNaoEncontradoException(id));
    }

    private void bloquearConta(Long usuarioId) {
        // Serializa as escritas da conta, inclusive o primeiro cadastro e o zeramento da lista.
        usuarios.buscarParaAlterar(usuarioId).orElseThrow(() -> new CredentialsExpiredException(null));
    }

    private void registrarAposCommit(String evento, String chave, Number valor) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.atInfo().addKeyValue(chave, valor).log(evento);
            }
        });
    }
}
