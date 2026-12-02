package br.com.gestaorisco.api.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.request.PedidoAjudaRequest;
import br.com.gestaorisco.api.dto.response.PedidoAjudaResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.StatusPedido;
import br.com.gestaorisco.api.repository.AreaRiscoRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import br.com.gestaorisco.api.repository.PedidoAjudaRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PedidoAjudaService {
    
    private static final double RAIO_KM = 5;

    private static final Set<StatusPedido> EM_ABERTO = Set.of(StatusPedido.ABERTO, StatusPedido.EM_ATENDIMENTO);

    private static final Map<StatusPedido, Set<StatusPedido>> TRANSICOES = new EnumMap<>(Map.of(
        StatusPedido.ABERTO, Set.of(StatusPedido.EM_ATENDIMENTO, StatusPedido.CANCELADO),
        StatusPedido.EM_ATENDIMENTO, Set.of(StatusPedido.CONCLUIDO, StatusPedido.CANCELADO),
        StatusPedido.CONCLUIDO, Set.of(),
        StatusPedido.CANCELADO, Set.of()
    ));

    private final PedidoAjudaRepository pedidoAjudaRepository;
    private final AreaRiscoRepository areaRiscoRepository;
    private final LocalidadeRepository localidadeRepository;
    private final UsuarioService usuarioService;
    private final SimulacaoService simulacaoService;

    @Transactional
    public PedidoAjudaResponse abrir(PedidoAjudaRequest req, Integer usuarioId){
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);

        PedidoAjuda pedido = new PedidoAjuda();
        pedido.setUsuario(usuario);
        pedido.setSimulacao(simulacao); // SOS do exercício só aparece para quem está na simulação
        pedido.setDescricao(req.descricao());
        pedido.setLatitude(req.latitude());
        pedido.setLongitude(req.longitude());
        AreaRisco area = resolverArea(req, simulacao);
        pedido.setAreaRisco(area);
        pedido.setLocalidade(resolverCidade(area, req.codigoIbge()));
        pedido.setStatus(StatusPedido.ABERTO);
        pedido.setDataHoraSolicitacao(LocalDateTime.now());

        return PedidoAjudaResponse.from(pedidoAjudaRepository.save(pedido));
    }

    /** Na simulação, só os pedidos feitos nela; fora, só os reais. */
    public List<PedidoAjudaResponse> meus(Integer usuarioId){
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);
        return pedidoAjudaRepository.findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(usuarioId, simulacao).stream()
            .map(PedidoAjudaResponse::from)
            .toList();
    }

    /**
     * Fila do agente. Sem status, traz os pedidos ainda em aberto (ABERTO e EM_ATENDIMENTO).
     * ibge e areaRiscoId são filtros opcionais (cidade e área de risco).
     * Agente na simulação vê só os pedidos dela; fora, só os reais.
     */
    public List<PedidoAjudaResponse> fila(StatusPedido status, String ibge, Integer areaRiscoId, Integer usuarioId){
        Usuario agente = usuarioService.exigirAgente(usuarioId);
        Set<StatusPedido> filtro = (status == null) ? EM_ABERTO : Set.of(status);
        boolean simulacao = simulacaoService.estaNaSimulacao(agente);
        return pedidoAjudaRepository.fila(filtro, ibge, areaRiscoId, simulacao).stream()
            .map(PedidoAjudaResponse::from)
            .toList();
    }

    @Transactional
    public PedidoAjudaResponse alterarStatus(Integer id, StatusPedido novo, Integer usuarioId){
        Usuario agente = usuarioService.exigirAgente(usuarioId);
        PedidoAjuda pedido = pedidoAjudaRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido "+ id+" não encontrado."));
        // pedido do outro "mundo" (simulação x real) não existe para este agente
        if (pedido.isSimulacao() != simulacaoService.estaNaSimulacao(agente))
            throw new RecursoNaoEncontradoException("Pedido "+ id+" não encontrado.");

        StatusPedido atual = pedido.getStatus();
        if(!TRANSICOES.getOrDefault(atual, Set.of()).contains(novo))
            throw new RegraNegocioException("Transição inválida: "+atual+" -> "+novo);

        mudarStatus(pedido, novo);
        return PedidoAjudaResponse.from(pedido);
    }

    /** O próprio morador cancela o pedido dele enquanto ainda não foi concluído. */
    @Transactional
    public PedidoAjudaResponse cancelar(Integer id, Integer usuarioId){
        usuarioService.buscar(usuarioId);
        PedidoAjuda pedido = pedidoAjudaRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido "+ id+" não encontrado."));
        if (!pedido.getUsuario().getId().equals(usuarioId))
            throw new AcessoNegadoException("Só quem abriu o pedido pode cancelá-lo.");
        if (!EM_ABERTO.contains(pedido.getStatus()))
            throw new RegraNegocioException("O pedido já foi " + pedido.getStatus().name().toLowerCase() + ".");

        mudarStatus(pedido, StatusPedido.CANCELADO);
        return PedidoAjudaResponse.from(pedido);
    }

    private static void mudarStatus(PedidoAjuda pedido, StatusPedido novo){
        pedido.setStatus(novo);
        LocalDateTime agora = LocalDateTime.now();
        if (novo == StatusPedido.EM_ATENDIMENTO) pedido.setDataHoraAtendimento(agora);
        if (novo == StatusPedido.CONCLUIDO || novo == StatusPedido.CANCELADO) pedido.setDataHoraEncerramento(agora);
    }

    /** A cidade vem da área; sem área, da cidade informada pelo morador. */
    private Localidade resolverCidade(AreaRisco area, String codigoIbge){
        if (area != null) return area.getLocalidade();
        if (codigoIbge == null) return null;
        return localidadeRepository.findByCodigoIbge(codigoIbge)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Cidade " + codigoIbge + " não encontrada."));
    }

    /** Área informada (precisa ser do mesmo "mundo" do pedido) ou a mais próxima do ponto. */
    private AreaRisco resolverArea(PedidoAjudaRequest req, boolean simulacao){
        if(req.areaRiscoId() != null)
            return areaRiscoRepository.findById(req.areaRiscoId())
                .filter(a -> a.isSimulacao() == simulacao)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                    "Área risco "+req.areaRiscoId() + " não encontrada."
                ));
        
        if(req.latitude() != null && req.longitude() != null)
            return areaRiscoRepository
                .maisProxima(req.latitude().doubleValue(), req.longitude().doubleValue(), RAIO_KM, simulacao)
                .flatMap(areaRiscoRepository::findById)
                .orElse(null);

        return null;
    }
}
