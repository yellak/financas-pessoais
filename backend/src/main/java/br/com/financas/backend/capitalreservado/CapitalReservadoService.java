package br.com.financas.backend.capitalreservado;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;

import br.com.financas.backend.usuario.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static br.com.financas.backend.capitalreservado.CapitalReservadoNaoEncontradoException.Recurso.PROPOSITO;
import static br.com.financas.backend.capitalreservado.CapitalReservadoNaoEncontradoException.Recurso.RESERVA;

@Service
@Transactional(readOnly = true)
public class CapitalReservadoService {

    private static final Logger log = LoggerFactory.getLogger(CapitalReservadoService.class);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final PropositoReservaRepository propositos;
    private final ReservaPendenteRepository reservas;
    private final CapitalReservadoConfiguracaoRepository configuracoes;
    private final UsuarioRepository usuarios;

    public CapitalReservadoService(PropositoReservaRepository propositos, ReservaPendenteRepository reservas,
            CapitalReservadoConfiguracaoRepository configuracoes, UsuarioRepository usuarios) {
        this.propositos = propositos;
        this.reservas = reservas;
        this.configuracoes = configuracoes;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CapitalReservadoResponse consultar(Long usuarioId) {
        return new CapitalReservadoResponse(listarPropositos(usuarioId), listarReservas(usuarioId),
                montarResumo(usuarioId));
    }

    public List<PropositoReservaResponse> listarPropositos(Long usuarioId) {
        return propositos.findAllByUsuarioIdOrderByIdAsc(usuarioId).stream().map(PropositoReserva::paraResposta).toList();
    }

    public PropositoReservaResponse buscarProposito(Long usuarioId, Long id) {
        return encontrarProposito(usuarioId, id).paraResposta();
    }

    @Transactional
    public PropositoReservaResponse criarProposito(Long usuarioId, PropositoReservaRequest request) {
        bloquearConta(usuarioId);
        var proposito = propositos.save(new PropositoReserva(usuarioId, request)).paraResposta();
        registrarAposCommit("Propósito de reserva criado", "propositoId", proposito.id());
        return proposito;
    }

    @Transactional
    public PropositoReservaResponse atualizarProposito(Long usuarioId, Long id, PropositoReservaRequest request) {
        bloquearConta(usuarioId);
        var proposito = encontrarProposito(usuarioId, id);
        proposito.atualizar(request);
        registrarAposCommit("Propósito de reserva atualizado", "propositoId", id);
        return proposito.paraResposta();
    }

    @Transactional
    public void excluirProposito(Long usuarioId, Long id) {
        bloquearConta(usuarioId);
        var proposito = encontrarProposito(usuarioId, id);
        if (proposito.temSaldoPositivo()) {
            throw new PropositoComSaldoPositivoException(id);
        }
        if (reservas.existsByUsuarioIdAndPropositoId(usuarioId, id)) {
            throw new PropositoComReservasPendentesException(id);
        }
        propositos.delete(proposito);
        registrarAposCommit("Propósito de reserva excluído", "propositoId", id);
    }

    public List<ReservaPendenteResponse> listarReservas(Long usuarioId) {
        return reservas.findAllByUsuarioIdOrderByIdAsc(usuarioId).stream().map(ReservaPendente::paraResposta).toList();
    }

    public ReservaPendenteResponse buscarReserva(Long usuarioId, Long id) {
        return encontrarReserva(usuarioId, id).paraResposta();
    }

    @Transactional
    public ReservaPendenteResponse criarReserva(Long usuarioId, ReservaPendenteRequest request) {
        bloquearConta(usuarioId);
        validarProposito(usuarioId, request.propositoId());
        var reserva = reservas.save(new ReservaPendente(usuarioId, request)).paraResposta();
        registrarAposCommit("Reserva pendente criada", "reservaId", reserva.id());
        return reserva;
    }

    @Transactional
    public ReservaPendenteResponse atualizarReserva(Long usuarioId, Long id, ReservaPendenteRequest request) {
        bloquearConta(usuarioId);
        var reserva = encontrarReserva(usuarioId, id);
        validarProposito(usuarioId, request.propositoId());
        reserva.atualizar(request);
        registrarAposCommit("Reserva pendente atualizada", "reservaId", id);
        return reserva.paraResposta();
    }

    @Transactional
    public void excluirReserva(Long usuarioId, Long id) {
        bloquearConta(usuarioId);
        reservas.delete(encontrarReserva(usuarioId, id));
        registrarAposCommit("Reserva pendente excluída", "reservaId", id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CapitalReservadoResumoResponse consultarResumo(Long usuarioId) {
        return montarResumo(usuarioId);
    }

    private CapitalReservadoResumoResponse montarResumo(Long usuarioId) {
        var saldos = propositos.somarPorLocal(usuarioId);
        var pendentes = reservas.somarPorLocal(usuarioId);
        var totalPendente = somar(pendentes);
        var esperado = configuracoes.buscarValorEsperado(usuarioId).orElse(ZERO);
        return new CapitalReservadoResumoResponse(totais(saldos, somar(saldos)), totais(pendentes, totalPendente),
                esperado.toPlainString(), totalPendente.compareTo(esperado) == 0);
    }

    @Transactional
    public void atualizarValorEsperado(Long usuarioId, ValorEsperadoRequest request) {
        bloquearConta(usuarioId);
        configuracoes.salvarValorEsperado(usuarioId, request.valorEsperado());
        registrarAposCommit("Valor esperado das reservas atualizado", "usuarioId", usuarioId);
    }

    @Transactional
    public void aplicarReservas(Long usuarioId) {
        bloquearConta(usuarioId);
        propositos.aplicarReservas(usuarioId);
        int aplicadas = reservas.excluirTodasDoUsuario(usuarioId);
        if (aplicadas > 0) {
            configuracoes.salvarValorEsperado(usuarioId, ZERO);
            registrarAposCommit("Reservas pendentes aplicadas", "reservasAplicadas", aplicadas);
        }
    }

    private PropositoReserva encontrarProposito(Long usuarioId, Long id) {
        return propositos.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new CapitalReservadoNaoEncontradoException(PROPOSITO, id));
    }

    private ReservaPendente encontrarReserva(Long usuarioId, Long id) {
        return reservas.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new CapitalReservadoNaoEncontradoException(RESERVA, id));
    }

    private void validarProposito(Long usuarioId, Long id) {
        if (!propositos.existsByIdAndUsuarioId(id, usuarioId)) {
            throw new CapitalReservadoNaoEncontradoException(PROPOSITO, id);
        }
    }

    private void bloquearConta(Long usuarioId) {
        // Serializa as escritas da conta, inclusive lançamentos criados enquanto outro lote é aplicado.
        usuarios.buscarParaAlterar(usuarioId).orElseThrow(() -> new CredentialsExpiredException(null));
    }

    private BigDecimal somar(List<TotalPorLocal> parcelas) {
        return parcelas.stream().map(TotalPorLocal::getValor).reduce(ZERO, BigDecimal::add);
    }

    private CapitalReservadoResumoResponse.Totais totais(List<TotalPorLocal> parcelas, BigDecimal total) {
        var porLocal = new EnumMap<LocalReserva, String>(LocalReserva.class);
        for (var local : LocalReserva.values()) {
            porLocal.put(local, ZERO.toPlainString());
        }
        for (var parcela : parcelas) {
            porLocal.put(parcela.getLocal(), parcela.getValor().toPlainString());
        }
        return new CapitalReservadoResumoResponse.Totais(total.toPlainString(), porLocal);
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
