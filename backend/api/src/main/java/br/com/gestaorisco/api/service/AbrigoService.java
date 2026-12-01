package br.com.gestaorisco.api.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.request.OperacaoAbrigoRequest;
import br.com.gestaorisco.api.dto.response.AbrigoProximoResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.GestaoAbrigo;
import br.com.gestaorisco.api.model.GestaoAbrigoId;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.OrgaoResponsavel;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.repository.AbrigoRepository;
import br.com.gestaorisco.api.repository.GestaoAbrigoRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AbrigoService {
    
    private final static int LIMITE_PADRAO = 5;
    private final static int LIMITE_MAXIMO = 20;

    // lista por cidade: o agente revisa os candidatos, que podem ser centenas
    private final static int LIMITE_CIDADE_PADRAO = 100;
    private final static int LIMITE_CIDADE_MAXIMO = 500;

    private static final double RAIO_TERRA_KM = 6370.986; // o mesmo das consultas em AbrigoRepository

    private final AbrigoRepository abrigoRepository;
    private final LocalidadeRepository localidadeRepository;
    private final GestaoAbrigoRepository gestaoAbrigoRepository;
    private final UsuarioService usuarioService;

    public List<AbrigoProximoResponse> proximos(double lat, double lng, Integer limite){

        int n = (limite == null) ? LIMITE_PADRAO : Math.max(1, Math.min(limite, LIMITE_MAXIMO));
        return abrigoRepository.proximos(lat, lng, n).stream()
            .map(AbrigoProximoResponse::from)
            .toList();
    }

    /**
     * Abrigos de uma cidade atendida, do mais perto ao mais longe do centro dela.
     * situacao nula = só ATIVO (o que o morador vê).
     */
    public List<AbrigoProximoResponse> daCidade(String codigoIbge, SituacaoAbrigo situacao, Integer limite){
        Localidade cidade = localidadeRepository.findByCodigoIbge(codigoIbge)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Cidade " + codigoIbge + " não encontrada."));
        if (!cidade.isAtendida())
            throw new RegraNegocioException("O SafeZone ainda não atende " + cidade.getNome() + ".");

        SituacaoAbrigo filtro = (situacao == null) ? SituacaoAbrigo.ATIVO : situacao;
        int n = (limite == null) ? LIMITE_CIDADE_PADRAO : Math.max(1, Math.min(limite, LIMITE_CIDADE_MAXIMO));
        return abrigoRepository.daCidade(cidade.getId(), filtro.name(), n).stream()
            .map(AbrigoProximoResponse::from)
            .toList();
    }

    /**
     * O agente informa capacidade, vagas e telefone. Um candidato passa a ATIVO
     * e fica sob gestão do órgão do agente.
     */
    @Transactional
    public AbrigoProximoResponse salvarOperacao(Integer id, OperacaoAbrigoRequest req, Integer usuarioId){
        Usuario agente = usuarioService.exigirAgente(usuarioId);
        Abrigo abrigo = abrigoRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Abrigo " + id + " não encontrado."));

        Localidade cidade = abrigo.getLocalidade();
        if (cidade == null || !cidade.isAtendida())
            throw new RegraNegocioException("Este abrigo não fica em uma cidade atendida pelo SafeZone.");
        if (req.vagasDisponiveis() > req.capacidadeTotal())
            throw new RegraNegocioException("As vagas não podem ser maiores que a capacidade.");

        abrigo.setCapacidadeTotal(req.capacidadeTotal());
        abrigo.setVagasDisponiveis(req.vagasDisponiveis());
        abrigo.setTelefone(req.telefone());
        abrigo.setSituacao(SituacaoAbrigo.ATIVO);

        vincularAoOrgao(agente.getOrgao(), abrigo);
        return AbrigoProximoResponse.from(abrigo, distanciaDoCentroKm(abrigo, cidade));
    }

    private void vincularAoOrgao(OrgaoResponsavel orgao, Abrigo abrigo){
        GestaoAbrigoId chave = new GestaoAbrigoId(orgao.getId(), abrigo.getId());
        if (!gestaoAbrigoRepository.existsById(chave))
            gestaoAbrigoRepository.save(new GestaoAbrigo(orgao, abrigo));
    }

    // mesma conta do banco (Haversine, AbrigoRepository), arredondada em 0,1 km
    static double distanciaDoCentroKm(Abrigo a, Localidade cidade){
        if (a.getLatitude() == null || cidade.getLatitude() == null) return 0;
        double lat1 = Math.toRadians(a.getLatitude().doubleValue());
        double lat2 = Math.toRadians(cidade.getLatitude().doubleValue());
        double dLat = lat2 - lat1;
        double dLng = Math.toRadians(cidade.getLongitude().doubleValue() - a.getLongitude().doubleValue());
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLng / 2), 2);
        double km = 2 * RAIO_TERRA_KM * Math.asin(Math.sqrt(h));
        return Math.round(km * 10) / 10.0;
    }
}
