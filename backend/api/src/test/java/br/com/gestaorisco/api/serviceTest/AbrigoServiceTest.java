package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.com.gestaorisco.api.dto.request.OperacaoAbrigoRequest;
import br.com.gestaorisco.api.dto.response.AbrigoProximoResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.GestaoAbrigo;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.OrgaoResponsavel;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.TipoAbrigo;
import br.com.gestaorisco.api.repository.AbrigoRepository;
import br.com.gestaorisco.api.repository.GestaoAbrigoRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import br.com.gestaorisco.api.service.UsuarioService;
import br.com.gestaorisco.api.service.AbrigoService;
import br.com.gestaorisco.api.view.AbrigoProximoView;

@ExtendWith(MockitoExtension.class)
class AbrigoServiceTest {

    @Mock AbrigoRepository abrigoRepository;
    @Mock LocalidadeRepository localidadeRepository;
    @Mock GestaoAbrigoRepository gestaoAbrigoRepository;
    @Mock UsuarioService usuarioService;

    @InjectMocks AbrigoService service;

    private AbrigoProximoView view(Integer id, double distanciaKm){
        return new AbrigoProximoView() {
            public Integer getId() { return id; }
            public String getNome() { return "Abrigo " + id; }
            public Integer getVagasDisponiveis() { return 40; }
            public String getTelefone() { return "1133334444"; }
            public BigDecimal getLatitude() { return new BigDecimal("-23.55"); }
            public BigDecimal getLongitude() { return new BigDecimal("-46.63"); }
            public Double getDistanciaKm() { return distanciaKm; }
            public String getLogradouro() { return "Rua A"; }
            public String getBairro() { return "Centro"; }
            public String getCep() { return "01000000"; }
            public Integer getCapacidadeTotal() { return 100; }
            public String getSituacao() { return "ATIVO"; }
            public String getTipo() { return "ESCOLA"; }
            public String getFonte() { return "OpenStreetMap"; }
        };
    }

    // ===================== proximos =====================

    // limite nulo usa o padrão de 5 abrigos
    @Test
    void proximos_limiteNulo_usaPadrao5(){
        when(abrigoRepository.proximos(-23.5, -46.6, 5)).thenReturn(List.of());

        service.proximos(-23.5, -46.6, null);

        verify(abrigoRepository).proximos(-23.5, -46.6, 5);
    }

    // limite é ajustado para ficar entre 1 e 20 antes de ir ao repository
    @ParameterizedTest(name = "limite {0} -> {1}")
    @CsvSource({
        "-5,  1",
        "0,   1",
        "1,   1",
        "10,  10",
        "20,  20",
        "21,  20",
        "100, 20"
    })
    void proximos_limiteAjustadoEntre1e20(int informado, int esperado){
        when(abrigoRepository.proximos(anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());

        service.proximos(-23.5, -46.6, informado);

        verify(abrigoRepository).proximos(-23.5, -46.6, esperado);
    }

    // coordenadas são repassadas ao repository sem alteração
    @Test
    void proximos_repassaCoordenadas(){
        when(abrigoRepository.proximos(anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());

        service.proximos(-22.9068, -43.1729, 3);

        verify(abrigoRepository).proximos(-22.9068, -43.1729, 3);
    }

    // converte cada resultado para response mantendo a ordem do repository (mais próximo primeiro)
    @Test
    void proximos_converteMantendoOrdem(){
        when(abrigoRepository.proximos(-23.5, -46.6, 5))
            .thenReturn(List.of(view(1, 0.8), view(2, 2.5), view(3, 4.1)));

        List<AbrigoProximoResponse> resp = service.proximos(-23.5, -46.6, null);

        assertThat(resp).extracting(AbrigoProximoResponse::id, AbrigoProximoResponse::distanciaKm)
            .containsExactly(tuple(1, 0.8), tuple(2, 2.5), tuple(3, 4.1));
    }

    // todos os campos da view são copiados para o response
    @Test
    void proximos_copiaTodosOsCampos(){
        when(abrigoRepository.proximos(-23.5, -46.6, 5)).thenReturn(List.of(view(7, 1.2)));

        AbrigoProximoResponse r = service.proximos(-23.5, -46.6, null).get(0);

        assertThat(r.id()).isEqualTo(7);
        assertThat(r.nome()).isEqualTo("Abrigo 7");
        assertThat(r.telefone()).isEqualTo("1133334444");
        assertThat(r.logradouro()).isEqualTo("Rua A");
        assertThat(r.bairro()).isEqualTo("Centro");
        assertThat(r.cep()).isEqualTo("01000000");
        assertThat(r.capacidadeTotal()).isEqualTo(100);
        assertThat(r.vagasDisponiveis()).isEqualTo(40);
        assertThat(r.latitude()).isEqualByComparingTo("-23.55");
        assertThat(r.longitude()).isEqualByComparingTo("-46.63");
        assertThat(r.distanciaKm()).isEqualTo(1.2);
    }

    // nenhum abrigo encontrado retorna lista vazia
    @Test
    void proximos_semAbrigos_retornaVazio(){
        when(abrigoRepository.proximos(anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());

        assertThat(service.proximos(-23.5, -46.6, 5)).isEmpty();
    }

    // ===================== daCidade =====================

    private static Localidade cidade(int id, boolean atendida) {
        Localidade l = new Localidade();
        l.setId(id);
        l.setNome("Petrópolis");
        l.setCodigoIbge("3303906");
        l.setAtendida(atendida);
        l.setLatitude(new BigDecimal("-22.507574"));
        l.setLongitude(new BigDecimal("-43.178536"));
        return l;
    }

    // sem situação, o morador vê só os abrigos ativos; limite padrão 100
    @Test
    void daCidade_semSituacao_buscaAtivosComLimitePadrao(){
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(cidade(8, true)));
        when(abrigoRepository.daCidade(8, "ATIVO", 100)).thenReturn(List.of(view(1, 0.4)));

        List<AbrigoProximoResponse> resp = service.daCidade("3303906", null, null);

        assertThat(resp).extracting(AbrigoProximoResponse::id).containsExactly(1);
        assertThat(resp.get(0).situacao()).isEqualTo(SituacaoAbrigo.ATIVO);
        assertThat(resp.get(0).tipo()).isEqualTo(TipoAbrigo.ESCOLA);
    }

    @ParameterizedTest(name = "limite {0} -> {1}")
    @CsvSource({ "0, 1", "250, 250", "9999, 500" })
    void daCidade_limiteAjustadoEntre1e500(int informado, int esperado){
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(cidade(8, true)));
        when(abrigoRepository.daCidade(anyInt(), anyString(), anyInt())).thenReturn(List.of());

        service.daCidade("3303906", SituacaoAbrigo.CANDIDATO, informado);

        verify(abrigoRepository).daCidade(8, "CANDIDATO", esperado);
    }

    @Test
    void daCidade_cidadeInexistente_lanca404(){
        when(localidadeRepository.findByCodigoIbge("9999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.daCidade("9999999", null, null))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void daCidade_cidadeNaoAtendida_lancaRegraNegocio(){
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(cidade(8, false)));

        assertThatThrownBy(() -> service.daCidade("3303906", null, null))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("não atende");
        verifyNoInteractions(abrigoRepository);
    }

    // ===================== salvarOperacao =====================

    private Usuario agente() {
        OrgaoResponsavel orgao = new OrgaoResponsavel();
        orgao.setId(3);
        Usuario u = new Usuario();
        u.setId(10);
        u.setOrgao(orgao);
        when(usuarioService.exigirAgente(10)).thenReturn(u);
        return u;
    }

    private Abrigo candidato(Localidade cidade) {
        Abrigo a = new Abrigo();
        a.setId(50);
        a.setNome("Escola Municipal Paulo Freire");
        a.setSituacao(SituacaoAbrigo.CANDIDATO);
        a.setTipo(TipoAbrigo.ESCOLA);
        a.setLocalidade(cidade);
        a.setLatitude(new BigDecimal("-22.513237"));
        a.setLongitude(new BigDecimal("-43.172338"));
        return a;
    }

    // confirmar candidato: grava os dados, vira ATIVO e passa à gestão do órgão do agente
    @Test
    void salvarOperacao_candidato_viraAtivoEVinculaAoOrgao(){
        agente();
        Abrigo a = candidato(cidade(8, true));
        when(abrigoRepository.findById(50)).thenReturn(Optional.of(a));
        when(gestaoAbrigoRepository.existsById(any())).thenReturn(false);

        AbrigoProximoResponse r = service.salvarOperacao(50, new OperacaoAbrigoRequest(150, 120, "2422420000"), 10);

        assertThat(a.getSituacao()).isEqualTo(SituacaoAbrigo.ATIVO);
        assertThat(a.getCapacidadeTotal()).isEqualTo(150);
        assertThat(a.getVagasDisponiveis()).isEqualTo(120);
        assertThat(a.getTelefone()).isEqualTo("2422420000");
        assertThat(r.situacao()).isEqualTo(SituacaoAbrigo.ATIVO);
        // ~0,9 km da sede de Petrópolis
        assertThat(r.distanciaKm()).isBetween(0.7, 1.1);
        verify(gestaoAbrigoRepository).save(any(GestaoAbrigo.class));
    }

    // abrigo já gerido pelo órgão: não duplica o vínculo
    @Test
    void salvarOperacao_jaGerido_naoDuplicaVinculo(){
        agente();
        Abrigo a = candidato(cidade(8, true));
        when(abrigoRepository.findById(50)).thenReturn(Optional.of(a));
        when(gestaoAbrigoRepository.existsById(any())).thenReturn(true);

        service.salvarOperacao(50, new OperacaoAbrigoRequest(150, 10, "2422420000"), 10);

        verify(gestaoAbrigoRepository, never()).save(any());
    }

    @Test
    void salvarOperacao_vagasMaioresQueCapacidade_lancaRegraNegocio(){
        agente();
        Abrigo a = candidato(cidade(8, true));
        when(abrigoRepository.findById(50)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.salvarOperacao(50, new OperacaoAbrigoRequest(10, 11, "2422420000"), 10))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("maiores que a capacidade");
        assertThat(a.getSituacao()).isEqualTo(SituacaoAbrigo.CANDIDATO);
    }

    @Test
    void salvarOperacao_cidadeNaoAtendida_lancaRegraNegocio(){
        agente();
        Abrigo a = candidato(cidade(2, false));
        when(abrigoRepository.findById(50)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.salvarOperacao(50, new OperacaoAbrigoRequest(10, 5, "2422420000"), 10))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("cidade atendida");
    }

    @Test
    void salvarOperacao_abrigoInexistente_lanca404(){
        agente();
        when(abrigoRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.salvarOperacao(99, new OperacaoAbrigoRequest(10, 5, "2422420000"), 10))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
