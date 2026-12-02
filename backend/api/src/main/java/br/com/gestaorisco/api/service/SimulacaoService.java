package br.com.gestaorisco.api.service;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.com.gestaorisco.api.dto.response.SimulacaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.LocalidadeRepository;

/**
 * Simulação do simpósio. Liga e desliga pela configuração (SIMULACAO_ATIVA), sem
 * deploy. Quem entra passa a "estar" no local da simulação (a faculdade); o
 * endereço real do usuário não muda.
 */
@Service
@Transactional(readOnly = true)
public class SimulacaoService {

    private final LocalidadeRepository localidadeRepository;
    private final UsuarioService usuarioService;

    private final boolean ativa;
    private final String local;
    private final String codigoIbge;
    private final BigDecimal latitude;
    private final BigDecimal longitude;

    public SimulacaoService(LocalidadeRepository localidadeRepository,
                            UsuarioService usuarioService,
                            @Value("${app.simulacao.ativa:false}") boolean ativa,
                            @Value("${app.simulacao.local:Faculdade}") String local,
                            @Value("${app.simulacao.codigo-ibge:3550308}") String codigoIbge,
                            @Value("${app.simulacao.latitude:}") String latitude,
                            @Value("${app.simulacao.longitude:}") String longitude) {
        this.localidadeRepository = localidadeRepository;
        this.usuarioService = usuarioService;
        this.ativa = ativa;
        this.local = local;
        this.codigoIbge = codigoIbge;
        this.latitude = StringUtils.hasText(latitude) ? new BigDecimal(latitude.trim()) : null;
        this.longitude = StringUtils.hasText(longitude) ? new BigDecimal(longitude.trim()) : null;
    }

    /** Configuração atual. Sem SIMULACAO_LAT/LNG, o ponto é o centro da cidade. */
    public SimulacaoResponse configuracao() {
        if (!ativa)
            return SimulacaoResponse.desligada();

        Localidade cidade = localidadeRepository.findByCodigoIbge(codigoIbge)
            .filter(Localidade::isAtendida)
            .orElseThrow(() -> new RegraNegocioException(
                "A cidade da simulação (" + codigoIbge + ") não é uma cidade atendida."));

        boolean temPonto = latitude != null && longitude != null;
        return new SimulacaoResponse(true, local,
            temPonto ? latitude : cidade.getLatitude(),
            temPonto ? longitude : cidade.getLongitude(),
            cidade.getCodigoIbge(), cidade.getNome(), cidade.getUf());
    }

    /**
     * O usuário está na simulação agora? (simulação ativa e ele entrou nela.)
     * Sem usuário (rota pública sem token), não.
     */
    public boolean emSimulacao(Integer usuarioId) {
        return ativa && usuarioId != null && usuarioService.buscar(usuarioId).isModoSimulacao();
    }

    /** Mesmo que {@link #emSimulacao(Integer)}, para quem já tem o usuário carregado. */
    public boolean estaNaSimulacao(Usuario usuario) {
        return ativa && usuario != null && usuario.isModoSimulacao();
    }

    /** Entra na simulação. Só vale com a simulação ativa. */
    @Transactional
    public UsuarioResponse entrar(Integer usuarioId) {
        if (!ativa)
            throw new RegraNegocioException("A simulação não está acontecendo agora.");
        Usuario usuario = usuarioService.buscar(usuarioId);
        usuario.setModoSimulacao(true);
        return UsuarioResponse.from(usuario);
    }

    /** Sai da simulação (vale mesmo com a simulação já desligada). */
    @Transactional
    public UsuarioResponse sair(Integer usuarioId) {
        Usuario usuario = usuarioService.buscar(usuarioId);
        usuario.setModoSimulacao(false);
        return UsuarioResponse.from(usuario);
    }
}
