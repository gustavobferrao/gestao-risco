package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import br.com.gestaorisco.api.dto.request.ConfirmarChegadaRequest;
import br.com.gestaorisco.api.dto.response.PedidoAjudaResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.Abrigo;
import br.com.gestaorisco.api.model.PedidoAjuda;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.model.enums.SituacaoAbrigo;
import br.com.gestaorisco.api.model.enums.SituacaoChegada;
import br.com.gestaorisco.api.model.enums.StatusPedido;
import br.com.gestaorisco.api.repository.AbrigoRepository;
import br.com.gestaorisco.api.repository.PedidoAjudaRepository;
import br.com.gestaorisco.api.service.ChegadaAbrigoService;
import br.com.gestaorisco.api.service.SimulacaoService;
import br.com.gestaorisco.api.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChegadaAbrigoServiceTest {

    @Mock PedidoAjudaRepository pedidoAjudaRepository;
    @Mock AbrigoRepository abrigoRepository;
    @Mock UsuarioService usuarioService;
    @Mock SimulacaoService simulacaoService;

    @InjectMocks ChegadaAbrigoService service;

    private Usuario usuario(int id, Perfil perfil) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNome("Pessoa " + id);
        u.setPerfil(perfil);
        return u;
    }

    private PedidoAjuda pedido(Usuario dono, StatusPedido status) {
        PedidoAjuda p = new PedidoAjuda();
        p.setId(15);
        p.setUsuario(dono);
        p.setDescricao("Água entrando");
        p.setStatus(status);
        return p;
    }

    private Abrigo abrigo(int vagas) {
        Abrigo a = new Abrigo();
        a.setId(3);
        a.setNome("Escola Central");
        a.setCapacidadeTotal(100);
        a.setVagasDisponiveis(vagas);
        a.setSituacao(SituacaoAbrigo.ATIVO);
        return a;
    }

    private void cenario(Usuario quem, PedidoAjuda p, boolean simulacao) {
        when(usuarioService.buscar(quem.getId())).thenReturn(quem);
        when(simulacaoService.estaNaSimulacao(quem)).thenReturn(simulacao);
        when(pedidoAjudaRepository.findById(15)).thenReturn(Optional.of(p));
    }

    @Test
    void confirmar_abrigo_ocupaVaga() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        Abrigo a = abrigo(10);
        cenario(dono, p, false);
        when(abrigoRepository.findById(3)).thenReturn(Optional.of(a));
        when(abrigoRepository.getReferenceById(3)).thenReturn(a);
        when(pedidoAjudaRepository.marcarChegada(eq(15), eq(SituacaoChegada.ABRIGO), any())).thenReturn(1);
        when(abrigoRepository.ocuparVaga(3)).thenReturn(1);

        PedidoAjudaResponse r = service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.ABRIGO, 3, null), 7);

        verify(abrigoRepository).ocuparVaga(3);
        assertThat(r.abrigoChegadaNome()).isEqualTo("Escola Central");
    }

    @Test
    void confirmar_abrigoLotado_recusa() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        cenario(dono, pedido(dono, StatusPedido.CONCLUIDO), false);
        when(abrigoRepository.findById(3)).thenReturn(Optional.of(abrigo(0)));
        when(pedidoAjudaRepository.marcarChegada(eq(15), any(), any())).thenReturn(1);
        when(abrigoRepository.ocuparVaga(3)).thenReturn(0);

        assertThatThrownBy(() -> service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.ABRIGO, 3, null), 7))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("lotado");
    }

    @Test
    void confirmar_naSimulacao_naoMexeNasVagasReais() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        p.setSimulacao(true);
        Abrigo a = abrigo(2);
        cenario(dono, p, true);
        when(abrigoRepository.findById(3)).thenReturn(Optional.of(a));
        when(abrigoRepository.getReferenceById(3)).thenReturn(a);
        when(pedidoAjudaRepository.marcarChegada(eq(15), any(), any())).thenReturn(1);
        when(pedidoAjudaRepository.countBySimulacaoTrueAndAbrigoChegadaIdAndDataHoraSaidaAbrigoIsNull(3)).thenReturn(1L);

        service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.ABRIGO, 3, null), 7);

        verify(abrigoRepository, never()).ocuparVaga(anyInt());
    }

    @Test
    void confirmar_naSimulacao_lotadoPeloExercicio() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        p.setSimulacao(true);
        cenario(dono, p, true);
        when(abrigoRepository.findById(3)).thenReturn(Optional.of(abrigo(2)));
        when(pedidoAjudaRepository.marcarChegada(eq(15), any(), any())).thenReturn(1);
        when(pedidoAjudaRepository.countBySimulacaoTrueAndAbrigoChegadaIdAndDataHoraSaidaAbrigoIsNull(3)).thenReturn(2L);

        assertThatThrownBy(() -> service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.ABRIGO, 3, null), 7))
            .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void confirmar_outraPessoa_403() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        Usuario outro = usuario(8, Perfil.CIDADAO);
        cenario(outro, pedido(dono, StatusPedido.CONCLUIDO), false);

        assertThatThrownBy(() -> service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.LOCAL_SEGURO, null, null), 8))
            .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void confirmar_pedidoNaoConcluido_recusa() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        cenario(dono, pedido(dono, StatusPedido.EM_ATENDIMENTO), false);

        assertThatThrownBy(() -> service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.LOCAL_SEGURO, null, null), 7))
            .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void confirmar_segundaResposta_recusa() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        cenario(dono, pedido(dono, StatusPedido.CONCLUIDO), false);
        when(pedidoAjudaRepository.marcarChegada(eq(15), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.LOCAL_SEGURO, null, null), 7))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("já respondeu");
    }

    @Test
    void confirmar_precisaAjuda_abreNovoPedido() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        cenario(dono, p, false);
        when(pedidoAjudaRepository.marcarChegada(eq(15), any(), any())).thenReturn(1);

        service.confirmar(15, new ConfirmarChegadaRequest(SituacaoChegada.PRECISA_AJUDA, null, "  ferido  "), 7);

        ArgumentCaptor<PedidoAjuda> novo = ArgumentCaptor.forClass(PedidoAjuda.class);
        verify(pedidoAjudaRepository).save(novo.capture());
        assertThat(novo.getValue().getStatus()).isEqualTo(StatusPedido.ABERTO);
        assertThat(novo.getValue().getPedidoOrigem()).isSameAs(p);
        assertThat(novo.getValue().getDescricao()).contains("#15").endsWith(": ferido");
    }

    @Test
    void saida_peloAgente_liberaVaga() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        Usuario agente = usuario(1, Perfil.AGENTE);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        p.setAbrigoChegada(abrigo(5));
        cenario(agente, p, false);
        when(pedidoAjudaRepository.marcarSaidaAbrigo(eq(15), any())).thenReturn(1);

        service.registrarSaida(15, 1);

        verify(abrigoRepository).liberarVaga(3);
    }

    @Test
    void saida_repetida_recusa() {
        Usuario dono = usuario(7, Perfil.CIDADAO);
        PedidoAjuda p = pedido(dono, StatusPedido.CONCLUIDO);
        p.setAbrigoChegada(abrigo(5));
        cenario(dono, p, false);
        when(pedidoAjudaRepository.marcarSaidaAbrigo(eq(15), any())).thenReturn(0);

        assertThatThrownBy(() -> service.registrarSaida(15, 7)).isInstanceOf(RegraNegocioException.class);
        verify(abrigoRepository, never()).liberarVaga(anyInt());
    }
}
