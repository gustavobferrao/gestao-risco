package br.com.gestaorisco.api.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.request.AvisoSeguroRequest;
import br.com.gestaorisco.api.dto.response.AvisoSeguroResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.AvisoSeguro;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.AlertaRepository;
import br.com.gestaorisco.api.repository.AreaRiscoRepository;
import br.com.gestaorisco.api.repository.AvisoSeguroRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import lombok.RequiredArgsConstructor;

/**
 * "Estou seguro": o morador avisa, pode desfazer, e o agente vê os avisos da cidade.
 * Um aviso vale por VALIDADE_HORAS; depois disso o morador volta a aparecer como sem aviso.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AvisoSeguroService {

    public static final int VALIDADE_HORAS = 24;
    private static final int MAX_HORAS_AGENTE = 24 * 7;

    private final AvisoSeguroRepository avisoSeguroRepository;
    private final AreaRiscoRepository areaRiscoRepository;
    private final LocalidadeRepository localidadeRepository;
    private final AlertaRepository alertaRepository;
    private final UsuarioService usuarioService;
    private final SimulacaoService simulacaoService;

    @Transactional
    public AvisoSeguroResponse avisar(AvisoSeguroRequest req, Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);

        AvisoSeguro aviso = new AvisoSeguro();
        aviso.setUsuario(usuario);
        aviso.setSimulacao(simulacao); // aviso do exercício só aparece para quem está na simulação
        aviso.setMensagem(req.mensagem() == null || req.mensagem().isBlank() ? null : req.mensagem().trim());

        AreaRisco area = req.areaRiscoId() == null ? null : areaRiscoRepository.findById(req.areaRiscoId())
            .filter(a -> a.isSimulacao() == simulacao) // área do outro "mundo" não existe para ele
            .orElseThrow(() -> new RecursoNaoEncontradoException("Área risco " + req.areaRiscoId() + " não encontrada."));
        aviso.setAreaRisco(area);

        if (area != null) {
            aviso.setLocalidade(area.getLocalidade());
        } else if (req.codigoIbge() != null) {
            aviso.setLocalidade(localidadeRepository.findByCodigoIbge(req.codigoIbge())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cidade " + req.codigoIbge() + " não encontrada.")));
        }

        if (req.alertaId() != null) {
            aviso.setAlerta(alertaRepository.findById(req.alertaId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Alerta " + req.alertaId() + " não encontrado.")));
        }

        return AvisoSeguroResponse.from(avisoSeguroRepository.save(aviso));
    }

    /** Aviso ainda válido do morador (das últimas VALIDADE_HORAS), se houver; na simulação, só o feito nela. */
    public Optional<AvisoSeguroResponse> meu(Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(usuario);
        return avisoSeguroRepository
            .findFirstByUsuarioIdAndSimulacaoAndDataHoraAfterOrderByDataHoraDesc(
                usuarioId, simulacao, LocalDateTime.now().minusHours(VALIDADE_HORAS))
            .map(AvisoSeguroResponse::from);
    }

    /** O morador desfaz o próprio aviso (o registro é apagado). */
    @Transactional
    public void desfazer(Integer id, Integer usuarioId) {
        usuarioService.buscar(usuarioId);
        AvisoSeguro aviso = avisoSeguroRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aviso " + id + " não encontrado."));
        if (!aviso.getUsuario().getId().equals(usuarioId))
            throw new AcessoNegadoException("Só quem avisou pode desfazer o aviso.");
        avisoSeguroRepository.delete(aviso);
    }

    /**
     * Para o agente: avisos da cidade nas últimas horas (padrão 24, máximo 7 dias).
     * Só o aviso mais recente de cada morador, para ninguém aparecer duas vezes.
     * Agente na simulação vê só os avisos dela; fora, só os reais.
     */
    public List<AvisoSeguroResponse> daCidade(String ibge, Integer horas, Integer usuarioId) {
        Usuario agente = usuarioService.exigirAgente(usuarioId);
        boolean simulacao = simulacaoService.estaNaSimulacao(agente);
        int janela = horas == null ? VALIDADE_HORAS : Math.clamp(horas, 1, MAX_HORAS_AGENTE);
        Set<Integer> moradores = new HashSet<>();
        return avisoSeguroRepository.daCidade(ibge, LocalDateTime.now().minusHours(janela), simulacao).stream()
            .filter(a -> moradores.add(a.getUsuario().getId()))
            .map(AvisoSeguroResponse::from)
            .toList();
    }
}
