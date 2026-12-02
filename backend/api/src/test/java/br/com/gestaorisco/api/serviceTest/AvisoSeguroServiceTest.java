package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.com.gestaorisco.api.dto.request.AvisoSeguroRequest;
import br.com.gestaorisco.api.dto.response.AvisoSeguroResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.model.Alerta;
import br.com.gestaorisco.api.model.AreaRisco;
import br.com.gestaorisco.api.model.AvisoSeguro;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.AlertaRepository;
import br.com.gestaorisco.api.repository.AreaRiscoRepository;
import br.com.gestaorisco.api.repository.AvisoSeguroRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import br.com.gestaorisco.api.service.AvisoSeguroService;
import br.com.gestaorisco.api.service.SimulacaoService;
import br.com.gestaorisco.api.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class AvisoSeguroServiceTest {

    @Mock AvisoSeguroRepository avisoSeguroRepository;
    @Mock AreaRiscoRepository areaRiscoRepository;
    @Mock LocalidadeRepository localidadeRepository;
    @Mock AlertaRepository alertaRepository;
    @Mock UsuarioService usuarioService;
    @Mock SimulacaoService simulacaoService;

    @InjectMocks AvisoSeguroService service;

    private Usuario usuario(int id) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNome("Morador " + id);
        return u;
    }

    private Localidade petropolis() {
        Localidade l = new Localidade();
        l.setCodigoIbge("3303906");
        l.setNome("Petrópolis");
        return l;
    }

    private void saveDevolveArgumento() {
        when(avisoSeguroRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // com área e alerta: a cidade vem da área, e o aviso fica ligado ao alerta
    @Test
    void avisar_comAreaEAlerta_usaCidadeDaArea() {
        AreaRisco area = new AreaRisco();
        area.setId(9);
        area.setNome("Alto da Serra");
        area.setLocalidade(petropolis());
        Alerta alerta = new Alerta();
        alerta.setId(14);
        alerta.setTipo("Risco de deslizamento");
        when(usuarioService.buscar(7)).thenReturn(usuario(7));
        when(areaRiscoRepository.findById(9)).thenReturn(Optional.of(area));
        when(alertaRepository.findById(14)).thenReturn(Optional.of(alerta));
        saveDevolveArgumento();

        AvisoSeguroResponse resp = service.avisar(new AvisoSeguroRequest("  Na casa da vizinha  ", 9, "3550308", 14), 7);

        assertThat(resp.cidade()).isEqualTo("Petrópolis");
        assertThat(resp.alertaTipo()).isEqualTo("Risco de deslizamento");
        assertThat(resp.mensagem()).isEqualTo("Na casa da vizinha");
        verifyNoInteractions(localidadeRepository);
    }

    // só a cidade, sem mensagem: mensagem fica nula
    @Test
    void avisar_soCidade_mensagemEmBrancoViraNula() {
        when(usuarioService.buscar(7)).thenReturn(usuario(7));
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(petropolis()));
        saveDevolveArgumento();

        AvisoSeguroResponse resp = service.avisar(new AvisoSeguroRequest("   ", null, "3303906", null), 7);

        assertThat(resp.mensagem()).isNull();
        assertThat(resp.areaRiscoId()).isNull();
        assertThat(resp.codigoIbge()).isEqualTo("3303906");
    }

    // alerta inexistente: 404 e nada é salvo
    @Test
    void avisar_alertaInexistente_lancaNaoEncontrado() {
        when(usuarioService.buscar(7)).thenReturn(usuario(7));
        when(alertaRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.avisar(new AvisoSeguroRequest(null, null, null, 99), 7))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(avisoSeguroRepository, never()).save(any());
    }

    // aviso de quem está na simulação sai marcado
    @Test
    void avisar_emSimulacao_marcaAviso() {
        Usuario u = usuario(7);
        when(usuarioService.buscar(7)).thenReturn(u);
        when(simulacaoService.estaNaSimulacao(u)).thenReturn(true);
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(petropolis()));
        ArgumentCaptor<AvisoSeguro> salvo = ArgumentCaptor.forClass(AvisoSeguro.class);
        saveDevolveArgumento();

        service.avisar(new AvisoSeguroRequest(null, null, "3303906", null), 7);

        verify(avisoSeguroRepository).save(salvo.capture());
        assertThat(salvo.getValue().isSimulacao()).isTrue();
    }

    // na simulação, área real informada não existe para ele
    @Test
    void avisar_emSimulacao_areaReal_lancaNaoEncontrado() {
        Usuario u = usuario(7);
        AreaRisco area = new AreaRisco();
        area.setId(9);
        when(usuarioService.buscar(7)).thenReturn(u);
        when(simulacaoService.estaNaSimulacao(u)).thenReturn(true);
        when(areaRiscoRepository.findById(9)).thenReturn(Optional.of(area));

        assertThatThrownBy(() -> service.avisar(new AvisoSeguroRequest(null, 9, null, null), 7))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(avisoSeguroRepository, never()).save(any());
    }

    // agente na simulação vê só os avisos dela
    @Test
    void daCidade_agenteEmSimulacao_filtraAvisosDaSimulacao() {
        Usuario agente = usuario(1);
        when(usuarioService.exigirAgente(1)).thenReturn(agente);
        when(simulacaoService.estaNaSimulacao(agente)).thenReturn(true);
        when(avisoSeguroRepository.daCidade(eq("3550308"), any(), eq(true))).thenReturn(List.of());

        service.daCidade("3550308", null, 1);

        verify(avisoSeguroRepository).daCidade(eq("3550308"), any(), eq(true));
    }

    // "meu" busca só avisos das últimas 24 h
    @Test
    void meu_buscaUltimas24h() {
        when(avisoSeguroRepository.findFirstByUsuarioIdAndSimulacaoAndDataHoraAfterOrderByDataHoraDesc(eq(7), eq(false), any()))
            .thenReturn(Optional.empty());

        assertThat(service.meu(7)).isEmpty();

        ArgumentCaptor<LocalDateTime> desde = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(avisoSeguroRepository).findFirstByUsuarioIdAndSimulacaoAndDataHoraAfterOrderByDataHoraDesc(eq(7), eq(false), desde.capture());
        assertThat(desde.getValue()).isBetween(LocalDateTime.now().minusHours(24).minusMinutes(1),
            LocalDateTime.now().minusHours(24).plusMinutes(1));
    }

    // desfazer: o dono apaga; outra pessoa não
    @Test
    void desfazer_dono_apaga_outro_lancaAcessoNegado() {
        AvisoSeguro aviso = new AvisoSeguro();
        aviso.setId(3);
        aviso.setUsuario(usuario(7));
        when(avisoSeguroRepository.findById(3)).thenReturn(Optional.of(aviso));

        assertThatThrownBy(() -> service.desfazer(3, 8)).isInstanceOf(AcessoNegadoException.class);
        verify(avisoSeguroRepository, never()).delete(any());

        service.desfazer(3, 7);
        verify(avisoSeguroRepository).delete(aviso);
    }

    // agente: janela de horas limitada a 7 dias
    @Test
    void daCidade_limitaJanela() {
        when(avisoSeguroRepository.daCidade(eq("3303906"), any(), eq(false))).thenReturn(List.of());

        service.daCidade("3303906", 10_000, 1);

        ArgumentCaptor<LocalDateTime> desde = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(avisoSeguroRepository).daCidade(eq("3303906"), desde.capture(), eq(false));
        assertThat(desde.getValue()).isAfter(LocalDateTime.now().minusDays(7).minusMinutes(1));
    }

    // cada morador aparece uma vez só: o aviso mais recente (a consulta já vem do mais novo)
    @Test
    void daCidade_umAvisoPorMorador() {
        AvisoSeguro novo = new AvisoSeguro(); novo.setId(2); novo.setUsuario(usuario(7));
        AvisoSeguro velho = new AvisoSeguro(); velho.setId(1); velho.setUsuario(usuario(7));
        AvisoSeguro outro = new AvisoSeguro(); outro.setId(3); outro.setUsuario(usuario(8));
        when(avisoSeguroRepository.daCidade(eq("3303906"), any(), eq(false))).thenReturn(List.of(novo, outro, velho));

        assertThat(service.daCidade("3303906", null, 1)).extracting(AvisoSeguroResponse::id).containsExactly(2, 3);
    }

    // quem não é agente não vê os avisos da cidade
    @Test
    void daCidade_naoAgente_lancaAcessoNegado() {
        when(usuarioService.exigirAgente(7)).thenThrow(new AcessoNegadoException("Apenas agentes"));

        assertThatThrownBy(() -> service.daCidade("3303906", null, 7)).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(avisoSeguroRepository);
    }
}
