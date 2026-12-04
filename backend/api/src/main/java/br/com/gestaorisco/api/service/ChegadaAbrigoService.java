package br.com.gestaorisco.api.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.com.gestaorisco.api.dto.request.ConfirmarChegadaRequest;
import br.com.gestaorisco.api.dto.response.AbrigoProximoResponse;
import br.com.gestaorisco.api.dto.response.PedidoAjudaResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import br.com.gestaorisco.api.model.enums.StatusPedido;
import br.com.gestaorisco.api.repository.AbrigoRepository;
import br.com.gestaorisco.api.repository.PedidoAjudaRepository;
import lombok.RequiredArgsConstructor;

/**
 * Depois que o agente conclui um pedido, o morador conta onde está:
 *  - ABRIGO: chegou a um abrigo, que perde uma vaga;
 *  - LOCAL_SEGURO: está em casa, com parentes etc.;
 *  - PRECISA_AJUDA: um novo pedido é aberto, ligado ao concluído.
 * Só o dono do pedido responde, uma vez só. Quando ele sai do abrigo
 * (ele mesmo ou um agente registra), a vaga volta.
 *
 * Na simulação as vagas reais nunca mudam: os abrigos são os de verdade.
 * As vagas do exercício são as reais menos quem confirmou chegada pela simulação.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChegadaAbrigoService {

    private static final int LIMITE_SUGESTOES = 5;
    // na simulação há filtro depois da busca: pede mais para sobrar o bastante
    private static final int LIMITE_BUSCA_SIMULACAO = 20;

    private final PedidoAjudaRepository pedidoAjudaRepository;
    private final AbrigoRepository abrigoRepository;
    private final UsuarioService usuarioService;
    private final SimulacaoService simulacaoService;

    @Transactional
    public PedidoAjudaResponse confirmar(Integer pedidoId, ConfirmarChegadaRequest req, Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);
        PedidoAjuda pedido = buscarDoMundo(pedidoId, simulacao);

        if (!pedido.getUsuario().getId().equals(usuarioId))
            throw new AcessoNegadoException("Só quem abriu o pedido pode confirmar a chegada.");
        if (pedido.getStatus() != StatusPedido.CONCLUIDO)
            throw new RegraNegocioException("A chegada só pode ser confirmada depois que o atendimento é concluído.");
        if (pedido.getSituacaoChegada() != null)
            throw new RegraNegocioException("Você já respondeu sobre este pedido.");

        SituacaoChegada situacao = req.situacao();
        Abrigo abrigo = null;
        if (situacao == SituacaoChegada.ABRIGO) {
            if (req.abrigoId() == null)
                throw new RegraNegocioException("Escolha o abrigo onde você chegou.");
            abrigo = abrigoRepository.findById(req.abrigoId())
                .filter(a -> a.getSituacao() == SituacaoAbrigo.ATIVO)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Abrigo " + req.abrigoId() + " não encontrado."));
        }

        LocalDateTime agora = LocalDateTime.now();
        // grava a resposta só se ninguém respondeu antes (duas abas, dois toques)
        if (pedidoAjudaRepository.marcarChegada(pedidoId, situacao, agora) == 0)
            throw new RegraNegocioException("Você já respondeu sobre este pedido.");

        if (abrigo != null) {
            ocuparVaga(abrigo, simulacao); // lotado: exceção, e a transação desfaz a resposta
        }

        pedido = pedidoAjudaRepository.findById(pedidoId).orElseThrow();
        if (abrigo != null) pedido.setAbrigoChegada(abrigoRepository.getReferenceById(abrigo.getId()));

        if (situacao == SituacaoChegada.PRECISA_AJUDA)
            pedidoAjudaRepository.save(continuacao(pedido, req.mensagem(), agora));

        return PedidoAjudaResponse.from(pedido);
    }

    /** O morador (dono do pedido) ou um agente registra que ele saiu do abrigo; a vaga volta. */
    @Transactional
    public PedidoAjudaResponse registrarSaida(Integer pedidoId, Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);
        PedidoAjuda pedido = buscarDoMundo(pedidoId, simulacao);

        boolean dono = pedido.getUsuario().getId().equals(usuarioId);
        boolean agente = usuario.getPerfil() == Perfil.AGENTE;
        if (!dono && !agente)
            throw new AcessoNegadoException("Só quem abriu o pedido ou um agente pode registrar a saída do abrigo.");
        if (pedido.getAbrigoChegada() == null)
            throw new RegraNegocioException("Este pedido não tem chegada a abrigo confirmada.");

        Integer abrigoId = pedido.getAbrigoChegada().getId();
        if (pedidoAjudaRepository.marcarSaidaAbrigo(pedidoId, LocalDateTime.now()) == 0)
            throw new RegraNegocioException("A saída do abrigo já foi registrada.");

        if (!pedido.isSimulacao()) abrigoRepository.liberarVaga(abrigoId);

        return PedidoAjudaResponse.from(pedidoAjudaRepository.findById(pedidoId).orElseThrow());
    }

    /**
     * Abrigos ativos e com vaga mais próximos, para o morador escolher onde chegou
     * (ou ir a outro, se o dele lotou). O ponto é o informado (GPS); sem ele, o do
     * pedido, o da área de risco ou o centro da cidade.
     */
    public List<AbrigoProximoResponse> sugeridos(Integer pedidoId, BigDecimal lat, BigDecimal lng, Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);
        PedidoAjuda pedido = buscarDoMundo(pedidoId, simulacao);
        if (!pedido.getUsuario().getId().equals(usuarioId))
            throw new AcessoNegadoException("Só quem abriu o pedido pode ver os abrigos sugeridos.");

        BigDecimal[] ponto = (lat != null && lng != null) ? new BigDecimal[] { lat, lng } : pontoDoPedido(pedido);
        if (ponto == null) return List.of();

        double la = ponto[0].doubleValue();
        double lo = ponto[1].doubleValue();
        if (!simulacao)
            return abrigoRepository.proximos(la, lo, LIMITE_SUGESTOES).stream().map(AbrigoProximoResponse::from).toList();

        return abrigoRepository.proximos(la, lo, LIMITE_BUSCA_SIMULACAO).stream()
            .map(AbrigoProximoResponse::from)
            .map(a -> a.comVagas(vagasNaSimulacao(a.id(), a.vagasDisponiveis())))
            .filter(a -> a.vagasDisponiveis() > 0)
            .limit(LIMITE_SUGESTOES)
            .toList();
    }

    // ---------------------------------------------------------------------

    /** Pedido do outro "mundo" (simulação x real) não existe para este usuário. */
    private PedidoAjuda buscarDoMundo(Integer id, boolean simulacao) {
        return pedidoAjudaRepository.findById(id)
            .filter(p -> p.isSimulacao() == simulacao)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido " + id + " não encontrado."));
    }

    private void ocuparVaga(Abrigo abrigo, boolean simulacao) {
        boolean ocupou = simulacao
            ? vagasNaSimulacao(abrigo.getId(), abrigo.getVagasDisponiveis()) > 0
            : abrigoRepository.ocuparVaga(abrigo.getId()) == 1;
        if (!ocupou)
            throw new RegraNegocioException("O abrigo " + abrigo.getNome() + " está lotado. Escolha outro abrigo próximo.");
    }

    private int vagasNaSimulacao(Integer abrigoId, Integer vagasReais) {
        long ocupadas = pedidoAjudaRepository.countBySimulacaoTrueAndAbrigoChegadaIdAndDataHoraSaidaAbrigoIsNull(abrigoId);
        return (int) Math.max(0, Objects.requireNonNullElse(vagasReais, 0) - ocupadas);
    }

    private static PedidoAjuda continuacao(PedidoAjuda origem, String mensagem, LocalDateTime agora) {
        PedidoAjuda novo = new PedidoAjuda();
        novo.setUsuario(origem.getUsuario());
        novo.setSimulacao(origem.isSimulacao());
        novo.setAreaRisco(origem.getAreaRisco());
        novo.setLocalidade(origem.getLocalidade());
        novo.setLatitude(origem.getLatitude());
        novo.setLongitude(origem.getLongitude());
        novo.setPedidoOrigem(origem);
        String texto = "Ainda preciso de ajuda (continuação do pedido #" + origem.getId() + ")";
        if (StringUtils.hasText(mensagem)) texto += ": " + mensagem.trim();
        novo.setDescricao(texto.length() > 1000 ? texto.substring(0, 1000) : texto);
        novo.setStatus(StatusPedido.ABERTO);
        novo.setDataHoraSolicitacao(agora);
        return novo;
    }

    private static BigDecimal[] pontoDoPedido(PedidoAjuda p) {
        if (p.getLatitude() != null && p.getLongitude() != null)
            return new BigDecimal[] { p.getLatitude(), p.getLongitude() };
        AreaRisco area = p.getAreaRisco();
        if (area != null && area.getLatitude() != null && area.getLongitude() != null)
            return new BigDecimal[] { area.getLatitude(), area.getLongitude() };
        Localidade cidade = p.getLocalidade();
        if (cidade != null && cidade.getLatitude() != null && cidade.getLongitude() != null)
            return new BigDecimal[] { cidade.getLatitude(), cidade.getLongitude() };
        return null;
    }
}
