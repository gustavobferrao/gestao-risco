package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.gestaorisco.api.dto.request.PerguntaSegurancaRequest;
import br.com.gestaorisco.api.dto.request.PerguntasSegurancaRequest;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.PerguntaSeguranca;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.PerguntaSegurancaRepository;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.security.LimiteTentativas;
import br.com.gestaorisco.api.service.PerguntaSegurancaService;

class PerguntaSegurancaServiceTest {

    // custo 4: rápido no teste, o algoritmo é o mesmo
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final PerguntaSegurancaRepository repo = mock(PerguntaSegurancaRepository.class);
    private final UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
    private final PerguntaSegurancaService service =
        new PerguntaSegurancaService(repo, usuarioRepo, encoder, new LimiteTentativas());

    private static List<PerguntaSegurancaRequest> tres() {
        return List.of(
            new PerguntaSegurancaRequest("Qual o nome do meu primeiro cachorro?", "Totó"),
            new PerguntaSegurancaRequest("Em que cidade nasci?", "São Paulo"),
            new PerguntaSegurancaRequest("Qual meu prato favorito?", "feijoada"));
    }

    private List<PerguntaSeguranca> gravadas() {
        return tres().stream().map(r -> {
            PerguntaSeguranca p = new PerguntaSeguranca();
            p.setPergunta(r.pergunta());
            p.setRespostaHash(encoder.encode(PerguntaSegurancaService.normalizar(r.resposta())));
            return p;
        }).toList();
    }

    @Test
    void normalizar_ignoraMaiusculasAcentosPontuacaoEEspacos() {
        assertThat(PerguntaSegurancaService.normalizar("  São   PAULO. ")).isEqualTo("sao paulo");
        assertThat(PerguntaSegurancaService.normalizar("Totó!")).isEqualTo(PerguntaSegurancaService.normalizar("toto"));
    }

    @Test
    void validar_exigeTresPerguntas() {
        assertThatThrownBy(() -> service.validar(null)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.validar(tres().subList(0, 2))).isInstanceOf(RegraNegocioException.class);
        assertThatNoException().isThrownBy(() -> service.validar(tres()));
    }

    @Test
    void validar_perguntasOuRespostasRepetidas_recusa() {
        var repetidas = List.of(tres().get(0), tres().get(0), tres().get(2));
        assertThatThrownBy(() -> service.validar(repetidas)).hasMessageContaining("diferentes");

        var respostasIguais = List.of(
            new PerguntaSegurancaRequest("Pergunta número um?", "abc"),
            new PerguntaSegurancaRequest("Pergunta número dois?", "ABC"),
            new PerguntaSegurancaRequest("Pergunta número três?", "xyz"));
        assertThatThrownBy(() -> service.validar(respostasIguais)).hasMessageContaining("respostas");
    }

    @Test
    void validar_respostaDentroDaPergunta_recusa() {
        var obvia = List.of(
            new PerguntaSegurancaRequest("Minha cor é azul?", "azul"), tres().get(1), tres().get(2));
        assertThatThrownBy(() -> service.validar(obvia)).hasMessageContaining("própria pergunta");
    }

    @Test
    void salvar_guardaSoHashDaRespostaNormalizada() {
        Usuario u = new Usuario();
        u.setId(3);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.salvar(u, tres());

        verify(repo).apagarDoUsuario(3);
        var captor = org.mockito.ArgumentCaptor.forClass(PerguntaSeguranca.class);
        verify(repo, times(3)).save(captor.capture());
        PerguntaSeguranca segunda = captor.getAllValues().get(1);
        assertThat(segunda.getOrdem()).isEqualTo(2);
        assertThat(segunda.getRespostaHash()).doesNotContain("Paulo").startsWith("$2");
        assertThat(encoder.matches("sao paulo", segunda.getRespostaHash())).isTrue();
    }

    @Test
    void conferir_todasCertas_mesmoComOutraGrafia() {
        assertThat(service.conferir(gravadas(), List.of("TOTO", "sao paulo!", " Feijoada "))).isTrue();
    }

    @Test
    void conferir_umaErrada_falha() {
        assertThat(service.conferir(gravadas(), List.of("toto", "rio de janeiro", "feijoada"))).isFalse();
    }

    @Test
    void atualizar_senhaAtualErrada_recusaSemGravar() {
        Usuario u = new Usuario();
        u.setId(3);
        u.setSenhaHash(encoder.encode("senhaCerta123"));
        when(usuarioRepo.findById(3)).thenReturn(Optional.of(u));

        assertThatThrownBy(() -> service.atualizar(3, new PerguntasSegurancaRequest("errada", tres())))
            .isInstanceOf(RegraNegocioException.class).hasMessage("Senha atual incorreta.");
        verify(repo, never()).save(any());
    }

    @Test
    void situacao_contaSoGoogle_naoDisponivel() {
        Usuario u = new Usuario();
        u.setId(4);
        when(usuarioRepo.findById(4)).thenReturn(Optional.of(u));

        assertThat(service.situacao(4).disponivel()).isFalse();
    }
}
