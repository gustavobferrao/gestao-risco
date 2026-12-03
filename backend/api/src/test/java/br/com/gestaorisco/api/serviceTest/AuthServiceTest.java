package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.gestaorisco.api.dto.request.CadastroRequest;
import br.com.gestaorisco.api.dto.request.LoginRequest;
import br.com.gestaorisco.api.dto.response.SessaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.exception.AcessoNegadoException;
import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.integracao.GoogleTokenVerifier;
import br.com.gestaorisco.api.integracao.GoogleTokenVerifier.GoogleUsuario;
import br.com.gestaorisco.api.model.OrgaoResponsavel;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.service.AuthService;
import br.com.gestaorisco.api.service.EnderecoUsuarioService;
import br.com.gestaorisco.api.service.TokenService;
import br.com.gestaorisco.api.dto.request.EnderecoRequest;
import br.com.gestaorisco.api.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UsuarioRepository usuarioRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock UsuarioService usuarioService;
    @Mock EnderecoUsuarioService enderecoUsuarioService;
    @Mock TokenService tokenService;
    @Mock GoogleTokenVerifier googleTokenVerifier;
    @Mock br.com.gestaorisco.api.service.PerguntaSegurancaService perguntaSegurancaService;
    @Mock br.com.gestaorisco.api.security.LimiteTentativas limiteTentativas;

    @InjectMocks AuthService service;

    @Captor ArgumentCaptor<Usuario> captor;

    private CadastroRequest cadastro(){
        return new CadastroRequest("Maria", "52998224725", "11987654321",
            "maria@email.com", "senhaForte123");
    }

    private Usuario usuarioSalvo(Perfil perfil, OrgaoResponsavel orgao){
        Usuario u = new Usuario();
        u.setId(1);
        u.setNome("Maria");
        u.setCpf("52998224725");
        u.setTelefone("11987654321");
        u.setEmail("maria@email.com");
        u.setSenhaHash("HASH");
        u.setPerfil(perfil);
        u.setOrgao(orgao);
        return u;
    }

    // ===================== cadastrar =====================

    // dados válidos: salva com os dados do request, senha em hash e perfil CIDADAO
    @Test
    void cadastrar_dadosValidos_salvaCidadaoComSenhaHash(){
        when(usuarioRepository.existsByEmail("maria@email.com")).thenReturn(false);
        when(usuarioRepository.existsByCpf("52998224725")).thenReturn(false);
        when(passwordEncoder.encode("senhaForte123")).thenReturn("HASH");
        when(usuarioRepository.save(any())).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId(1);
            return u;
        });

        when(tokenService.emitir(any())).thenReturn("TOKEN");

        SessaoResponse sessao = service.cadastrar(cadastro());
        UsuarioResponse resp = sessao.usuario();

        assertThat(sessao.token()).isEqualTo("TOKEN");
        verify(usuarioRepository).save(captor.capture());
        Usuario salvo = captor.getValue();
        assertThat(salvo.getNome()).isEqualTo("Maria");
        assertThat(salvo.getCpf()).isEqualTo("52998224725");
        assertThat(salvo.getTelefone()).isEqualTo("11987654321");
        assertThat(salvo.getEmail()).isEqualTo("maria@email.com");
        assertThat(salvo.getSenhaHash()).isEqualTo("HASH").isNotEqualTo("senhaForte123");
        assertThat(salvo.getPerfil()).isEqualTo(Perfil.CIDADAO);
        assertThat(salvo.getOrgao()).isNull();

        assertThat(resp.id()).isEqualTo(1);
        assertThat(resp.perfil()).isEqualTo(Perfil.CIDADAO);
        assertThat(resp.orgaoId()).isNull();
    }

    // sem endereço: o serviço de endereço nem é chamado
    @Test
    void cadastrar_semEndereco_naoSalvaEndereco(){
        when(usuarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode(any())).thenReturn("HASH");

        service.cadastrar(cadastro());

        verifyNoInteractions(enderecoUsuarioService);
    }

    // com endereço: salva o endereço para o usuário recém-criado
    @Test
    void cadastrar_comEndereco_salvaEnderecoDoUsuarioCriado(){
        when(passwordEncoder.encode(any())).thenReturn("HASH");
        when(usuarioRepository.save(any())).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId(7);
            return u;
        });
        EnderecoRequest endereco = new EnderecoRequest("25620003", "Rua do Imperador", "100", null, "Centro",
            null, true);
        CadastroRequest req = new CadastroRequest("Maria", "52998224725", "11987654321",
            "maria@email.com", "senhaForte123", endereco);

        service.cadastrar(req);

        verify(enderecoUsuarioService).salvar(argThat((Usuario u) -> u.getId() == 7), eq(endereco));
    }

    // e-mail já cadastrado lança regra de negócio, não checa CPF e nada é salvo
    @Test
    void cadastrar_emailDuplicado_lancaRegraNegocio(){
        when(usuarioRepository.existsByEmail("maria@email.com")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(cadastro()))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("E-mail já cadastrado");
        verify(usuarioRepository, never()).existsByCpf(any());
        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    // CPF já cadastrado lança regra de negócio e nada é salvo
    @Test
    void cadastrar_cpfDuplicado_lancaRegraNegocio(){
        when(usuarioRepository.existsByEmail("maria@email.com")).thenReturn(false);
        when(usuarioRepository.existsByCpf("52998224725")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(cadastro()))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("CPF já cadastrado");
        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    // ===================== login =====================

    // credenciais corretas retornam os dados públicos do usuário
    @Test
    void login_credenciaisCorretas_retornaUsuario(){
        when(usuarioRepository.findByEmail("maria@email.com"))
            .thenReturn(Optional.of(usuarioSalvo(Perfil.CIDADAO, null)));
        when(passwordEncoder.matches("senhaForte123", "HASH")).thenReturn(true);

        when(tokenService.emitir(argThat(u -> u.getId() == 1))).thenReturn("TOKEN");

        SessaoResponse sessao = service.login(new LoginRequest("maria@email.com", "senhaForte123"));
        UsuarioResponse resp = sessao.usuario();

        assertThat(sessao.token()).isEqualTo("TOKEN");
        assertThat(resp.id()).isEqualTo(1);
        assertThat(resp.email()).isEqualTo("maria@email.com");
        assertThat(resp.perfil()).isEqualTo(Perfil.CIDADAO);
    }

    // login de agente retorna também os dados do órgão
    @Test
    void login_agente_retornaOrgao(){
        OrgaoResponsavel orgao = new OrgaoResponsavel();
        orgao.setId(3);
        orgao.setNome("Defesa Civil");
        when(usuarioRepository.findByEmail("maria@email.com"))
            .thenReturn(Optional.of(usuarioSalvo(Perfil.AGENTE, orgao)));
        when(passwordEncoder.matches("senhaForte123", "HASH")).thenReturn(true);

        UsuarioResponse resp = service.login(new LoginRequest("maria@email.com", "senhaForte123")).usuario();

        assertThat(resp.perfil()).isEqualTo(Perfil.AGENTE);
        assertThat(resp.orgaoId()).isEqualTo(3);
        assertThat(resp.orgaoNome()).isEqualTo("Defesa Civil");
    }

    // e-mail inexistente lança credenciais inválidas sem checar senha
    @Test
    void login_emailInexistente_lancaCredenciaisInvalidas(){
        when(usuarioRepository.findByEmail("x@email.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("x@email.com", "qualquer")))
            .isInstanceOf(CredenciaisInvalidasException.class);
        verifyNoInteractions(passwordEncoder);
    }

    // senha errada lança credenciais inválidas
    @Test
    void login_senhaErrada_lancaCredenciaisInvalidas(){
        when(usuarioRepository.findByEmail("maria@email.com"))
            .thenReturn(Optional.of(usuarioSalvo(Perfil.CIDADAO, null)));
        when(passwordEncoder.matches("errada", "HASH")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("maria@email.com", "errada")))
            .isInstanceOf(CredenciaisInvalidasException.class);
    }

    // e-mail inexistente e senha errada geram a mesma mensagem (não revela qual falhou)
    @Test
    void login_emailOuSenhaErrados_mesmaMensagem(){
        when(usuarioRepository.findByEmail("x@email.com")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("maria@email.com"))
            .thenReturn(Optional.of(usuarioSalvo(Perfil.CIDADAO, null)));
        when(passwordEncoder.matches("errada", "HASH")).thenReturn(false);

        Throwable emailErrado = catchThrowable(() -> service.login(new LoginRequest("x@email.com", "errada")));
        Throwable senhaErrada = catchThrowable(() -> service.login(new LoginRequest("maria@email.com", "errada")));

        assertThat(emailErrado).isInstanceOf(CredenciaisInvalidasException.class);
        assertThat(senhaErrada).isInstanceOf(CredenciaisInvalidasException.class)
            .hasMessage(emailErrado.getMessage());
    }

    // conta só do Google (sem senha): mesma resposta de senha errada, sem chamar o BCrypt
    @Test
    void login_contaSoDoGoogle_lancaCredenciaisInvalidas(){
        Usuario soGoogle = usuarioSalvo(Perfil.CIDADAO, null);
        soGoogle.setSenhaHash(null);
        soGoogle.setGoogleSub("google-123");
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(soGoogle));

        assertThatThrownBy(() -> service.login(new LoginRequest("maria@email.com", "qualquer")))
            .isInstanceOf(CredenciaisInvalidasException.class)
            .hasMessage("E-mail ou senha inválidos");
        verifyNoInteractions(passwordEncoder);
    }

    // ===================== entrarComGoogle =====================

    // primeiro acesso: cria CIDADAO só com nome, e-mail e sub; sem CPF, telefone, senha ou órgão
    @Test
    void google_contaNova_criaCidadaoSemDadosExtras(){
        when(googleTokenVerifier.verificar("ID")).thenReturn(new GoogleUsuario("google-123", "Ana@Gmail.com", "Ana Souza"));
        when(usuarioRepository.findByGoogleSub("google-123")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("ana@gmail.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any())).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId(42);
            return u;
        });
        when(tokenService.emitir(any())).thenReturn("TOKEN");

        SessaoResponse sessao = service.entrarComGoogle("ID");

        verify(usuarioRepository).save(captor.capture());
        Usuario criado = captor.getValue();
        assertThat(criado.getNome()).isEqualTo("Ana Souza");
        assertThat(criado.getEmail()).isEqualTo("ana@gmail.com"); // e-mail normalizado
        assertThat(criado.getGoogleSub()).isEqualTo("google-123");
        assertThat(criado.getPerfil()).isEqualTo(Perfil.CIDADAO);
        assertThat(criado.getCpf()).isNull();
        assertThat(criado.getTelefone()).isNull();
        assertThat(criado.getSenhaHash()).isNull();
        assertThat(criado.getOrgao()).isNull();
        assertThat(sessao.token()).isEqualTo("TOKEN");
        assertThat(sessao.usuario().id()).isEqualTo(42);
        verifyNoInteractions(passwordEncoder);
    }

    // conta Google sem nome: usa a parte do e-mail antes do @
    @Test
    void google_semNome_usaInicioDoEmail(){
        when(googleTokenVerifier.verificar("ID")).thenReturn(new GoogleUsuario("google-9", "joao.silva@gmail.com", null));
        when(usuarioRepository.findByGoogleSub("google-9")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("joao.silva@gmail.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.entrarComGoogle("ID");

        verify(usuarioRepository).save(captor.capture());
        assertThat(captor.getValue().getNome()).isEqualTo("joao.silva");
    }

    // já entrou pelo Google antes: acha pelo sub, não cria nem procura por e-mail
    @Test
    void google_subConhecido_entraSemCriar(){
        Usuario existente = usuarioSalvo(Perfil.CIDADAO, null);
        existente.setGoogleSub("google-123");
        when(googleTokenVerifier.verificar("ID")).thenReturn(new GoogleUsuario("google-123", "maria@email.com", "Maria"));
        when(usuarioRepository.findByGoogleSub("google-123")).thenReturn(Optional.of(existente));

        SessaoResponse sessao = service.entrarComGoogle("ID");

        assertThat(sessao.usuario().id()).isEqualTo(1);
        verify(usuarioRepository, never()).findByEmail(any());
        verify(usuarioRepository, never()).save(any());
    }

    // agente já cadastrado com senha entra pelo Google com o mesmo e-mail: grava o sub e continua agente
    @Test
    void google_agenteJaCadastrado_vinculaSubEContinuaAgente(){
        OrgaoResponsavel orgao = new OrgaoResponsavel();
        orgao.setId(3);
        Usuario agente = usuarioSalvo(Perfil.AGENTE, orgao);
        when(googleTokenVerifier.verificar("ID")).thenReturn(new GoogleUsuario("google-777", "maria@email.com", "Maria"));
        when(usuarioRepository.findByGoogleSub("google-777")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(agente));

        SessaoResponse sessao = service.entrarComGoogle("ID");

        assertThat(agente.getGoogleSub()).isEqualTo("google-777");
        assertThat(agente.getSenhaHash()).isEqualTo("HASH"); // a senha continua valendo
        assertThat(sessao.usuario().perfil()).isEqualTo(Perfil.AGENTE);
        assertThat(sessao.usuario().orgaoId()).isEqualTo(3);
        verify(usuarioRepository, never()).save(any());
    }

    // e-mail já ligado a OUTRA conta Google: recusa, não troca o dono
    @Test
    void google_emailDeOutraContaGoogle_lancaCredenciaisInvalidas(){
        Usuario existente = usuarioSalvo(Perfil.CIDADAO, null);
        existente.setGoogleSub("google-antigo");
        when(googleTokenVerifier.verificar("ID")).thenReturn(new GoogleUsuario("google-novo", "maria@email.com", "Maria"));
        when(usuarioRepository.findByGoogleSub("google-novo")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("maria@email.com")).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.entrarComGoogle("ID"))
            .isInstanceOf(CredenciaisInvalidasException.class);
        assertThat(existente.getGoogleSub()).isEqualTo("google-antigo");
        verifyNoInteractions(tokenService);
    }

    // token recusado pelo verificador: nada é consultado nem criado
    @Test
    void google_tokenInvalido_naoConsultaNemCria(){
        when(googleTokenVerifier.verificar("FALSO"))
            .thenThrow(new CredenciaisInvalidasException("Não foi possível confirmar o login com Google. Tente de novo."));

        assertThatThrownBy(() -> service.entrarComGoogle("FALSO"))
            .isInstanceOf(CredenciaisInvalidasException.class);
        verifyNoInteractions(usuarioRepository, tokenService);
    }

    // ===================== cadastrarAgente =====================

    // agente cadastra agente: perfil AGENTE e o órgão de quem cadastrou (nunca do corpo)
    @Test
    void cadastrarAgente_porAgente_salvaAgenteNoOrgaoDoCriador(){
        OrgaoResponsavel orgao = new OrgaoResponsavel();
        orgao.setId(3);
        orgao.setNome("Defesa Civil");
        Usuario criador = usuarioSalvo(Perfil.AGENTE, orgao);
        when(usuarioService.exigirAgente(10)).thenReturn(criador);
        when(usuarioRepository.existsByEmail("maria@email.com")).thenReturn(false);
        when(usuarioRepository.existsByCpf("52998224725")).thenReturn(false);
        when(passwordEncoder.encode("senhaForte123")).thenReturn("HASH");
        when(usuarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UsuarioResponse resp = service.cadastrarAgente(cadastro(), 10);

        verify(usuarioRepository).save(captor.capture());
        assertThat(captor.getValue().getPerfil()).isEqualTo(Perfil.AGENTE);
        assertThat(captor.getValue().getOrgao()).isSameAs(orgao);
        assertThat(captor.getValue().getSenhaHash()).isEqualTo("HASH");
        assertThat(resp.orgaoId()).isEqualTo(3);
    }

    // quem não é agente é barrado antes de qualquer gravação
    @Test
    void cadastrarAgente_porCidadao_lancaAcessoNegadoENaoSalva(){
        when(usuarioService.exigirAgente(2))
            .thenThrow(new AcessoNegadoException("Operação permitida apenas para agentes."));

        assertThatThrownBy(() -> service.cadastrarAgente(cadastro(), 2))
            .isInstanceOf(AcessoNegadoException.class);
        verify(usuarioRepository, never()).save(any());
    }

    // mesmas regras de duplicidade do cadastro público
    @Test
    void cadastrarAgente_emailDuplicado_lancaRegraNegocio(){
        when(usuarioService.exigirAgente(10)).thenReturn(usuarioSalvo(Perfil.AGENTE, new OrgaoResponsavel()));
        when(usuarioRepository.existsByEmail("maria@email.com")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrarAgente(cadastro(), 10))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("E-mail já cadastrado");
        verify(usuarioRepository, never()).save(any());
    }
}
