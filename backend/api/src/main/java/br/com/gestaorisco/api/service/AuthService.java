package br.com.gestaorisco.api.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.request.CadastroRequest;
import br.com.gestaorisco.api.dto.request.LoginRequest;
import br.com.gestaorisco.api.dto.request.RegrasSenha;
import br.com.gestaorisco.api.dto.response.SessaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.integracao.GoogleTokenVerifier;
import br.com.gestaorisco.api.integracao.GoogleTokenVerifier.GoogleUsuario;
import br.com.gestaorisco.api.model.OrgaoResponsavel;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.model.enums.Perfil;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.security.LimiteTentativas;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {
    
    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;
    private final PasswordEncoder passwordEncoder;
    private final EnderecoUsuarioService enderecoUsuarioService;
    private final TokenService tokenService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final PerguntaSegurancaService perguntaSegurancaService;
    private final LimiteTentativas limiteTentativas;

    /** Mesma mensagem para e-mail inexistente, senha errada ou conta só do Google. */
    static final String MENSAGEM_LOGIN_INVALIDO = "E-mail ou senha inválidos";
    private static final String TIPO_LOGIN = "login";

    private static final int TAMANHO_MAXIMO_NOME = 150;

    // cadastro público: perfil é sempre CIDADAO, nunca vem do request. Já devolve a sessão.
    // Exige as 3 perguntas de segurança (são o único jeito de recuperar a senha).
    @Transactional
    public SessaoResponse cadastrar(CadastroRequest req) {
        perguntaSegurancaService.validar(req.perguntasSeguranca());
        Usuario usuario = criarUsuario(req, Perfil.CIDADAO, null);
        perguntaSegurancaService.salvar(usuario, req.perguntasSeguranca());
        return sessao(usuario);
    }

    /**
     * Um agente cadastra outro agente (o agente funciona como administrador).
     * O novo agente entra no mesmo órgão de quem o cadastrou: o órgão nunca vem do corpo.
     */
    @Transactional
    public UsuarioResponse cadastrarAgente(CadastroRequest req, Integer agenteId) {
        Usuario criador = usuarioService.exigirAgente(agenteId);
        return UsuarioResponse.from(criarUsuario(req, Perfil.AGENTE, criador.getOrgao()));
    }

    // As perguntas de segurança do request são ignoradas aqui: o novo agente cadastra as dele em Preferências.
    private Usuario criarUsuario(CadastroRequest req, Perfil perfil, OrgaoResponsavel orgao) {
        RegrasSenha.exigirValida(req.senha());

        if (usuarioRepository.existsByEmail(req.email()))
            throw new RegraNegocioException("E-mail já cadastrado");

        if (usuarioRepository.existsByCpf(req.cpf()))
            throw new RegraNegocioException("CPF já cadastrado");

        Usuario usuario = new Usuario();
        usuario.setNome(req.nome());
        usuario.setCpf(req.cpf());
        usuario.setTelefone(req.telefone());
        usuario.setEmail(req.email());
        usuario.setSenhaHash(passwordEncoder.encode(req.senha()));
        usuario.setPerfil(perfil);
        usuario.setOrgao(orgao);

        Usuario salvo = usuarioRepository.save(usuario);

        // endereço é opcional; se vier inválido, a transação desfaz o usuário também
        if (req.endereco() != null)
            enderecoUsuarioService.salvar(salvo, req.endereco());

        return salvo;
    }

    public SessaoResponse login(LoginRequest req) {
        // Depois de 5 erros seguidos o e-mail fica bloqueado por 15 minutos (429 genérico),
        // inclusive e-mails que não existem, para o bloqueio não revelar quem tem conta.
        limiteTentativas.exigirLiberado(TIPO_LOGIN, req.email());
        // Mesma mensagem para e-mail ou senha errados: não revela qual falhou.
        // Conta só do Google (sem senha) também cai aqui.
        Optional<SessaoResponse> sessao = usuarioRepository.findByEmail(req.email())
            .filter(u -> u.getSenhaHash() != null && passwordEncoder.matches(req.senha(), u.getSenhaHash()))
            .map(this::sessao);
        if (sessao.isEmpty()) {
            limiteTentativas.registrarFalha(TIPO_LOGIN, req.email());
            throw new CredenciaisInvalidasException(MENSAGEM_LOGIN_INVALIDO);
        }
        limiteTentativas.limpar(TIPO_LOGIN, req.email());
        return sessao.get();
    }

    /**
     * Login com Google. Procura a conta pelo sub do Google; se não achar, pelo
     * e-mail (é assim que um usuário já cadastrado, inclusive agente, passa a
     * entrar pelo Google); se não existir, cria um CIDADAO sem CPF, telefone e senha.
     */
    @Transactional
    public SessaoResponse entrarComGoogle(String idToken) {
        GoogleUsuario google = googleTokenVerifier.verificar(idToken);
        String email = google.email().trim().toLowerCase(Locale.ROOT);

        Usuario usuario = usuarioRepository.findByGoogleSub(google.sub())
            .or(() -> vincularPorEmail(email, google.sub()))
            .orElseGet(() -> criarComGoogle(google, email));
        return sessao(usuario);
    }

    private Optional<Usuario> vincularPorEmail(String email, String googleSub) {
        return usuarioRepository.findByEmail(email).map(u -> {
            // e-mail já ligado a OUTRA conta Google: não troca a conta de dono
            if (u.getGoogleSub() != null)
                throw new CredenciaisInvalidasException("Este e-mail já está ligado a outra conta Google.");
            u.setGoogleSub(googleSub); // gravado no fim da transação
            return u;
        });
    }

    private Usuario criarComGoogle(GoogleUsuario google, String email) {
        Usuario usuario = new Usuario();
        usuario.setNome(nomeDaConta(google.nome(), email));
        usuario.setEmail(email);
        usuario.setGoogleSub(google.sub());
        usuario.setPerfil(Perfil.CIDADAO);
        return usuarioRepository.save(usuario);
    }

    // sem nome na conta Google, usa a parte do e-mail antes do @
    private static String nomeDaConta(String nome, String email) {
        String base = (nome == null || nome.isBlank()) ? email.substring(0, email.indexOf('@')) : nome.trim();
        return base.length() > TAMANHO_MAXIMO_NOME ? base.substring(0, TAMANHO_MAXIMO_NOME) : base;
    }

    private SessaoResponse sessao(Usuario usuario) {
        return new SessaoResponse(tokenService.emitir(usuario), UsuarioResponse.from(usuario));
    }
}
