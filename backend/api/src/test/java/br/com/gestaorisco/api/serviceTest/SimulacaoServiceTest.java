package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import br.com.gestaorisco.api.dto.response.SimulacaoResponse;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import br.com.gestaorisco.api.service.SimulacaoService;
import br.com.gestaorisco.api.service.UsuarioService;

class SimulacaoServiceTest {

    private final LocalidadeRepository localidadeRepository = mock(LocalidadeRepository.class);
    private final UsuarioService usuarioService = mock(UsuarioService.class);

    private SimulacaoService service(boolean ativa, String lat, String lng) {
        return new SimulacaoService(localidadeRepository, usuarioService, ativa, "Faculdade Teste", "3550308", lat, lng);
    }

    private static Localidade saoPaulo(boolean atendida) {
        Localidade l = new Localidade();
        l.setNome("São Paulo");
        l.setUf("SP");
        l.setCodigoIbge("3550308");
        l.setLatitude(new BigDecimal("-23.550500"));
        l.setLongitude(new BigDecimal("-46.633300"));
        l.setAtendida(atendida);
        return l;
    }

    private static Usuario usuario() {
        Usuario u = new Usuario();
        u.setId(7);
        u.setNome("Visitante");
        u.setEmail("visitante@gmail.com");
        u.setPerfil(Perfil.CIDADAO);
        return u;
    }

    // desligada: só "ativa = false", sem consultar a cidade
    @Test
    void configuracao_desligada_naoConsultaCidade() {
        SimulacaoResponse resp = service(false, "", "").configuracao();

        assertThat(resp.ativa()).isFalse();
        assertThat(resp.local()).isNull();
        verifyNoInteractions(localidadeRepository);
    }

    // ligada com o ponto da faculdade: usa o ponto e a cidade dele
    @Test
    void configuracao_comPonto_usaPontoDaFaculdade() {
        when(localidadeRepository.findByCodigoIbge("3550308")).thenReturn(Optional.of(saoPaulo(true)));

        SimulacaoResponse resp = service(true, "-23.5880", "-46.6820").configuracao();

        assertThat(resp.ativa()).isTrue();
        assertThat(resp.local()).isEqualTo("Faculdade Teste");
        assertThat(resp.latitude()).isEqualByComparingTo("-23.5880");
        assertThat(resp.longitude()).isEqualByComparingTo("-46.6820");
        assertThat(resp.cidade()).isEqualTo("São Paulo");
        assertThat(resp.uf()).isEqualTo("SP");
    }

    // ligada sem SIMULACAO_LAT/LNG: cai no centro da cidade
    @Test
    void configuracao_semPonto_usaCentroDaCidade() {
        when(localidadeRepository.findByCodigoIbge("3550308")).thenReturn(Optional.of(saoPaulo(true)));

        SimulacaoResponse resp = service(true, "", " ").configuracao();

        assertThat(resp.latitude()).isEqualByComparingTo("-23.5505");
        assertThat(resp.longitude()).isEqualByComparingTo("-46.6333");
    }

    // cidade configurada não atendida: erro claro em vez de uma simulação quebrada
    @Test
    void configuracao_cidadeNaoAtendida_lancaRegraNegocio() {
        when(localidadeRepository.findByCodigoIbge("3550308")).thenReturn(Optional.of(saoPaulo(false)));

        assertThatThrownBy(() -> service(true, "", "").configuracao())
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("3550308");
    }

    // em simulação: ativa e o usuário entrou nela
    @Test
    void emSimulacao_ativaEUsuarioNoModo_true() {
        Usuario u = usuario();
        u.setModoSimulacao(true);
        when(usuarioService.buscar(7)).thenReturn(u);

        assertThat(service(true, "", "").emSimulacao(7)).isTrue();
    }

    // usuário fora do modo, simulação desligada ou sem usuário: false
    @Test
    void emSimulacao_casosFalsos() {
        Usuario u = usuario();
        when(usuarioService.buscar(7)).thenReturn(u);
        assertThat(service(true, "", "").emSimulacao(7)).isFalse();

        u.setModoSimulacao(true);
        assertThat(service(false, "", "").emSimulacao(7)).isFalse();
        assertThat(service(true, "", "").emSimulacao(null)).isFalse();
    }

    // entrar: liga o modo do usuário e devolve o usuário atualizado
    @Test
    void entrar_ativa_ligaModoDoUsuario() {
        Usuario u = usuario();
        when(usuarioService.buscar(7)).thenReturn(u);

        var resp = service(true, "", "").entrar(7);

        assertThat(u.isModoSimulacao()).isTrue();
        assertThat(resp.modoSimulacao()).isTrue();
    }

    // entrar com a simulação desligada: recusa e não mexe no usuário
    @Test
    void entrar_desligada_lancaRegraNegocio() {
        assertThatThrownBy(() -> service(false, "", "").entrar(7))
            .isInstanceOf(RegraNegocioException.class);
        verifyNoInteractions(usuarioService);
    }

    // sair: desliga o modo, mesmo com a simulação já desligada
    @Test
    void sair_desligaModoMesmoComSimulacaoDesligada() {
        Usuario u = usuario();
        u.setModoSimulacao(true);
        when(usuarioService.buscar(7)).thenReturn(u);

        var resp = service(false, "", "").sair(7);

        assertThat(u.isModoSimulacao()).isFalse();
        assertThat(resp.modoSimulacao()).isFalse();
    }
}
