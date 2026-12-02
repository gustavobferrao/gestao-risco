package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
import br.com.gestaorisco.api.service.PedidoAjudaService;
import br.com.gestaorisco.api.service.SimulacaoService;
import br.com.gestaorisco.api.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class PedidoAjudaServiceTest {

    @Mock PedidoAjudaRepository pedidoAjudaRepository;
    @Mock AreaRiscoRepository areaRiscoRepository;
    @Mock LocalidadeRepository localidadeRepository;
    @Mock UsuarioService usuarioService;
    @Mock SimulacaoService simulacaoService;

    @InjectMocks PedidoAjudaService service;

    @Captor ArgumentCaptor<PedidoAjuda> captor;

    private Usuario usuario(){
        Usuario u = new Usuario();
        u.setId(1);
        u.setNome("Maria");
        return u;
    }

    private PedidoAjuda pedido(StatusPedido status){
        PedidoAjuda p = new PedidoAjuda();
        p.setId(10);
        p.setUsuario(usuario());
        p.setStatus(status);
        return p;
    }

    private AreaRisco area(Integer id){
        AreaRisco a = new AreaRisco();
        a.setId(id);
        a.setNome("Área " + id);
        return a;
    }

    // Faz o save devolver o próprio objeto recebido, como se o banco tivesse salvo
    private void saveDevolveArgumento(){
        when(pedidoAjudaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ===================== alterarStatus =====================

    @ParameterizedTest(name = "{0} -> {1} deve ser válido? {2}")
    @CsvSource({
        "ABERTO,         EM_ATENDIMENTO, true",
        "ABERTO,         CANCELADO,      true",
        "ABERTO,         CONCLUIDO,      false",
        "EM_ATENDIMENTO, CONCLUIDO,      true",
        "EM_ATENDIMENTO, CANCELADO,      true",
        "EM_ATENDIMENTO, ABERTO,         false",
        "CONCLUIDO,      ABERTO,         false",
        "CONCLUIDO,      CANCELADO,      false",
        "CANCELADO,      ABERTO,         false",
        "CANCELADO,      EM_ATENDIMENTO, false"
    })
    void alterarStatus_respeitaTransicoes(StatusPedido atual, StatusPedido novo, boolean valido){
        PedidoAjuda p = pedido(atual);
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(p));

        if (valido){
            assertThat(service.alterarStatus(10, novo, 1).status()).isEqualTo(novo);
        } else{
            assertThatThrownBy(() -> service.alterarStatus(10, novo, 1))
                .isInstanceOf(RegraNegocioException.class);
            assertThat(p.getStatus()).isEqualTo(atual);
        }
    }

    // pedido inexistente lança recurso não encontrado
    @Test
    void alterarStatus_pedidoInexistente_lancaNaoEncontrado(){
        when(pedidoAjudaRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.alterarStatus(99, StatusPedido.CANCELADO, 1))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    // quem não é agente não consegue alterar e o pedido nem é buscado
    @Test
    void alterarStatus_naoAgente_lancaAcessoNegado(){
        when(usuarioService.exigirAgente(1)).thenThrow(new AcessoNegadoException("Apenas agentes"));

        assertThatThrownBy(() -> service.alterarStatus(10, StatusPedido.CANCELADO, 1))
            .isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(pedidoAjudaRepository);
    }

    // ===================== abrir =====================

    // com areaRiscoId informado usa essa área e não busca a mais próxima
    @Test
    void abrir_comAreaId_usaAreaInformada(){
        var req = new PedidoAjudaRequest("Alagamento", 5, null, null);
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(areaRiscoRepository.findById(5)).thenReturn(Optional.of(area(5)));
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(req, 1);

        verify(pedidoAjudaRepository).save(captor.capture());
        PedidoAjuda salvo = captor.getValue();
        assertThat(salvo.getStatus()).isEqualTo(StatusPedido.ABERTO);
        assertThat(salvo.getDataHoraSolicitacao()).isNotNull();
        assertThat(salvo.getDescricao()).isEqualTo("Alagamento");
        assertThat(salvo.getUsuario().getId()).isEqualTo(1);
        assertThat(resp.areaRiscoId()).isEqualTo(5);
        verify(areaRiscoRepository, never()).maisProxima(anyDouble(), anyDouble(), anyDouble(), anyBoolean());
    }

    // areaRiscoId que não existe lança recurso não encontrado e nada é salvo
    @Test
    void abrir_areaIdInexistente_lancaNaoEncontrado(){
        var req = new PedidoAjudaRequest("Alagamento", 99, null, null);
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(areaRiscoRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.abrir(req, 1))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(pedidoAjudaRepository, never()).save(any());
    }

    // só coordenadas: busca a área mais próxima num raio de 5 km
    @Test
    void abrir_soCoordenadas_usaAreaMaisProxima(){
        var req = new PedidoAjudaRequest("Deslizamento", null,
            new BigDecimal("-23.5"), new BigDecimal("-46.6"));
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(areaRiscoRepository.maisProxima(-23.5, -46.6, 5.0, false)).thenReturn(Optional.of(7));
        when(areaRiscoRepository.findById(7)).thenReturn(Optional.of(area(7)));
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(req, 1);

        assertThat(resp.areaRiscoId()).isEqualTo(7);
        assertThat(resp.latitude()).isEqualByComparingTo("-23.5");
        assertThat(resp.longitude()).isEqualByComparingTo("-46.6");
        verify(areaRiscoRepository).maisProxima(-23.5, -46.6, 5.0, false);
    }

    // só coordenadas e nenhuma área no raio: pedido é salvo sem área
    @Test
    void abrir_soCoordenadas_semAreaNoRaio_salvaSemArea(){
        var req = new PedidoAjudaRequest("Deslizamento", null,
            new BigDecimal("-23.5"), new BigDecimal("-46.6"));
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(areaRiscoRepository.maisProxima(-23.5, -46.6, 5.0, false)).thenReturn(Optional.empty());
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(req, 1);

        assertThat(resp.areaRiscoId()).isNull();
        assertThat(resp.areaRiscoNome()).isNull();
        verify(pedidoAjudaRepository).save(any());
        verify(areaRiscoRepository, never()).findById(any());
    }

    // sem área e sem coordenadas: não consulta áreas e salva sem área
    @Test
    void abrir_semAreaESemCoordenadas_salvaSemArea(){
        var req = new PedidoAjudaRequest("Preciso de ajuda", null, null, null);
        when(usuarioService.buscar(1)).thenReturn(usuario());
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(req, 1);

        assertThat(resp.areaRiscoId()).isNull();
        verifyNoInteractions(areaRiscoRepository);
    }

    // usuário inexistente lança recurso não encontrado e nada é salvo
    @Test
    void abrir_usuarioInexistente_lancaNaoEncontrado(){
        var req = new PedidoAjudaRequest("Alagamento", null, null, null);
        when(usuarioService.buscar(99)).thenThrow(new RecursoNaoEncontradoException("Usuário 99 não encontrado."));

        assertThatThrownBy(() -> service.abrir(req, 99))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(pedidoAjudaRepository);
    }

    // ===================== fila =====================

    // status nulo traz os pedidos em aberto (ABERTO e EM_ATENDIMENTO)
    @Test
    void fila_statusNulo_trazEmAberto(){
        when(pedidoAjudaRepository.fila(Set.of(StatusPedido.ABERTO, StatusPedido.EM_ATENDIMENTO), null, null, false))
            .thenReturn(List.of(pedido(StatusPedido.ABERTO)));

        List<PedidoAjudaResponse> resp = service.fila(null, null, null, 1);

        assertThat(resp).hasSize(1);
    }

    // status, cidade e área são repassados ao repository
    @Test
    void fila_filtros_repassados(){
        when(pedidoAjudaRepository.fila(Set.of(StatusPedido.EM_ATENDIMENTO), "3303906", 9, false))
            .thenReturn(List.of(pedido(StatusPedido.EM_ATENDIMENTO), pedido(StatusPedido.EM_ATENDIMENTO)));

        List<PedidoAjudaResponse> resp = service.fila(StatusPedido.EM_ATENDIMENTO, "3303906", 9, 1);

        assertThat(resp).hasSize(2)
            .allMatch(p -> p.status() == StatusPedido.EM_ATENDIMENTO);
    }

    // quem não é agente não vê a fila
    @Test
    void fila_naoAgente_lancaAcessoNegado(){
        when(usuarioService.exigirAgente(1)).thenThrow(new AcessoNegadoException("Apenas agentes"));

        assertThatThrownBy(() -> service.fila(null, null, null, 1))
            .isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(pedidoAjudaRepository);
    }

    // ===================== simulação =====================

    // SOS de quem está na simulação sai marcado e só procura áreas da simulação
    @Test
    void abrir_emSimulacao_marcaPedidoEBuscaAreaDaSimulacao(){
        Usuario u = usuario();
        var req = new PedidoAjudaRequest("Alagamento", null, new BigDecimal("-23.5"), new BigDecimal("-46.6"));
        when(usuarioService.buscar(1)).thenReturn(u);
        when(simulacaoService.estaNaSimulacao(u)).thenReturn(true);
        when(areaRiscoRepository.maisProxima(-23.5, -46.6, 5.0, true)).thenReturn(Optional.empty());
        saveDevolveArgumento();

        service.abrir(req, 1);

        verify(pedidoAjudaRepository).save(captor.capture());
        assertThat(captor.getValue().isSimulacao()).isTrue();
    }

    // na simulação, área real informada não existe para ele (e vice-versa)
    @Test
    void abrir_emSimulacao_areaReal_lancaNaoEncontrado(){
        Usuario u = usuario();
        when(usuarioService.buscar(1)).thenReturn(u);
        when(simulacaoService.estaNaSimulacao(u)).thenReturn(true);
        when(areaRiscoRepository.findById(5)).thenReturn(Optional.of(area(5)));

        assertThatThrownBy(() -> service.abrir(new PedidoAjudaRequest("Alagamento", 5, null, null), 1))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(pedidoAjudaRepository, never()).save(any());
    }

    // "meus" de quem está na simulação: só os pedidos feitos nela
    @Test
    void meus_emSimulacao_buscaPedidosDaSimulacao(){
        Usuario u = usuario();
        when(usuarioService.buscar(1)).thenReturn(u);
        when(simulacaoService.estaNaSimulacao(u)).thenReturn(true);
        when(pedidoAjudaRepository.findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(1, true)).thenReturn(List.of());

        assertThat(service.meus(1)).isEmpty();
        verify(pedidoAjudaRepository).findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(1, true);
    }

    // fila do agente na simulação: só os pedidos dela
    @Test
    void fila_agenteEmSimulacao_filtraPedidosDaSimulacao(){
        Usuario agente = usuario();
        when(usuarioService.exigirAgente(1)).thenReturn(agente);
        when(simulacaoService.estaNaSimulacao(agente)).thenReturn(true);
        when(pedidoAjudaRepository.fila(any(), any(), any(), eq(true))).thenReturn(List.of());

        service.fila(null, null, null, 1);

        verify(pedidoAjudaRepository).fila(any(), any(), any(), eq(true));
    }

    // agente fora da simulação não mexe em pedido da simulação
    @Test
    void alterarStatus_pedidoDaSimulacao_agenteFora_lancaNaoEncontrado(){
        PedidoAjuda p = pedido(StatusPedido.ABERTO);
        p.setSimulacao(true);
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.alterarStatus(10, StatusPedido.EM_ATENDIMENTO, 1))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThat(p.getStatus()).isEqualTo(StatusPedido.ABERTO);
    }

    // ===================== meus =====================

    // retorna os pedidos do usuário convertidos para response
    @Test
    void meus_retornaPedidosDoUsuario(){
        when(pedidoAjudaRepository.findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(1, false))
            .thenReturn(List.of(pedido(StatusPedido.ABERTO), pedido(StatusPedido.CONCLUIDO)));

        List<PedidoAjudaResponse> resp = service.meus(1);

        assertThat(resp).extracting(PedidoAjudaResponse::status)
            .containsExactly(StatusPedido.ABERTO, StatusPedido.CONCLUIDO);
        assertThat(resp).allMatch(p -> p.usuarioId().equals(1));
    }

    // usuário sem pedidos recebe lista vazia
    @Test
    void meus_semPedidos_retornaListaVazia(){
        when(pedidoAjudaRepository.findByUsuarioIdAndSimulacaoOrderByDataHoraSolicitacaoDesc(1, false)).thenReturn(List.of());

        assertThat(service.meus(1)).isEmpty();
    }

    // usuário inexistente lança 404 em vez de devolver lista vazia
    @Test
    void meus_usuarioInexistente_lancaNaoEncontrado(){
        when(usuarioService.buscar(99)).thenThrow(new RecursoNaoEncontradoException("Usuário 99 não encontrado."));

        assertThatThrownBy(() -> service.meus(99))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(pedidoAjudaRepository);
    }

    // ===================== cidade e horários =====================

    private Localidade cidade(String ibge, String nome){
        Localidade l = new Localidade();
        l.setCodigoIbge(ibge);
        l.setNome(nome);
        return l;
    }

    // com área, a cidade do pedido é a da área (o código informado é ignorado)
    @Test
    void abrir_comArea_usaCidadeDaArea(){
        AreaRisco a = area(5);
        a.setLocalidade(cidade("3303906", "Petrópolis"));
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(areaRiscoRepository.findById(5)).thenReturn(Optional.of(a));
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(new PedidoAjudaRequest("Deslizamento", 5, null, null, "3550308"), 1);

        assertThat(resp.codigoIbge()).isEqualTo("3303906");
        assertThat(resp.cidade()).isEqualTo("Petrópolis");
        verifyNoInteractions(localidadeRepository);
    }

    // sem área ("outro lugar na cidade"), a cidade vem do código informado
    @Test
    void abrir_semArea_usaCidadeInformada(){
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(cidade("3303906", "Petrópolis")));
        saveDevolveArgumento();

        PedidoAjudaResponse resp = service.abrir(new PedidoAjudaRequest("Preciso de abrigo", null, null, null, "3303906"), 1);

        assertThat(resp.areaRiscoId()).isNull();
        assertThat(resp.cidade()).isEqualTo("Petrópolis");
    }

    // cidade inexistente: 404 e nada é salvo
    @Test
    void abrir_cidadeInexistente_lancaNaoEncontrado(){
        when(usuarioService.buscar(1)).thenReturn(usuario());
        when(localidadeRepository.findByCodigoIbge("9999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.abrir(new PedidoAjudaRequest("Ajuda", null, null, null, "9999999"), 1))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(pedidoAjudaRepository, never()).save(any());
    }

    // iniciar o atendimento e concluir guardam os horários
    @Test
    void alterarStatus_guardaHorarios(){
        PedidoAjuda p = pedido(StatusPedido.ABERTO);
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(p));

        service.alterarStatus(10, StatusPedido.EM_ATENDIMENTO, 1);
        assertThat(p.getDataHoraAtendimento()).isNotNull();
        assertThat(p.getDataHoraEncerramento()).isNull();

        service.alterarStatus(10, StatusPedido.CONCLUIDO, 1);
        assertThat(p.getDataHoraEncerramento()).isNotNull();
    }

    // ===================== cancelar (morador) =====================

    // o dono cancela um pedido em aberto
    @Test
    void cancelar_dono_cancelaEGuardaHorario(){
        PedidoAjuda p = pedido(StatusPedido.EM_ATENDIMENTO);
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(p));

        PedidoAjudaResponse resp = service.cancelar(10, 1);

        assertThat(resp.status()).isEqualTo(StatusPedido.CANCELADO);
        assertThat(p.getDataHoraEncerramento()).isNotNull();
    }

    // outra pessoa não cancela o pedido
    @Test
    void cancelar_outroUsuario_lancaAcessoNegado(){
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(pedido(StatusPedido.ABERTO)));

        assertThatThrownBy(() -> service.cancelar(10, 2))
            .isInstanceOf(AcessoNegadoException.class);
    }

    // pedido já concluído não pode ser cancelado
    @Test
    void cancelar_concluido_lancaRegraNegocio(){
        when(pedidoAjudaRepository.findById(10)).thenReturn(Optional.of(pedido(StatusPedido.CONCLUIDO)));

        assertThatThrownBy(() -> service.cancelar(10, 1))
            .isInstanceOf(RegraNegocioException.class);
    }
}
