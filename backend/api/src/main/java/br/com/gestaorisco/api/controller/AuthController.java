package br.com.gestaorisco.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.request.CadastroRequest;
import br.com.gestaorisco.api.dto.request.LoginRequest;
import br.com.gestaorisco.api.dto.request.GoogleLoginRequest;
import br.com.gestaorisco.api.dto.request.RecuperacaoEmailRequest;
import br.com.gestaorisco.api.dto.request.RedefinirSenhaRequest;
import br.com.gestaorisco.api.dto.request.VerificarRespostasRequest;
import br.com.gestaorisco.api.dto.response.PerguntasRecuperacaoResponse;
import br.com.gestaorisco.api.dto.response.RespostasConferidasResponse;
import br.com.gestaorisco.api.dto.response.SessaoResponse;
import br.com.gestaorisco.api.service.AuthService;
import br.com.gestaorisco.api.service.RecuperacaoSenhaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RecuperacaoSenhaService recuperacaoSenhaService;

    // perfil é sempre CIDADAO: definido no service, nunca vem do corpo. Já devolve o token.
    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    public SessaoResponse cadastrar(@RequestBody @Valid CadastroRequest req) {
        return authService.cadastrar(req);
    }

    // e-mail e senha: devolve o token do SafeZone e os dados do usuário (id, perfil e órgão)
    @PostMapping("/login")
    public SessaoResponse login(@RequestBody @Valid LoginRequest req) {
        return authService.login(req);
    }

    // ID token do Google (Google Identity Services): cria a conta no primeiro acesso
    @PostMapping("/google")
    public SessaoResponse google(@RequestBody @Valid GoogleLoginRequest req) {
        return authService.entrarComGoogle(req.idToken());
    }

    // ===================== senha esquecida (perguntas de segurança) =====================
    // POST (e não GET) para o e-mail não ficar em log de acesso nem no histórico.

    // 1) e-mail -> as 3 perguntas. Nunca diz se o e-mail existe.
    @PostMapping("/recuperacao/perguntas")
    public PerguntasRecuperacaoResponse perguntasRecuperacao(@RequestBody @Valid RecuperacaoEmailRequest req) {
        return recuperacaoSenhaService.perguntas(req.email());
    }

    // 2) as 3 respostas -> comprovante para trocar a senha (401 genérico se alguma estiver errada)
    @PostMapping("/recuperacao/respostas")
    public RespostasConferidasResponse conferirRespostas(@RequestBody @Valid VerificarRespostasRequest req) {
        return recuperacaoSenhaService.conferir(req.email(), req.respostas());
    }

    // 3) comprovante + senha nova -> 204. As sessões abertas da conta caem.
    @PostMapping("/recuperacao/senha")
    public ResponseEntity<Void> redefinirSenha(@RequestBody @Valid RedefinirSenhaRequest req) {
        recuperacaoSenhaService.redefinir(req.tokenRedefinicao(), req.novaSenha());
        return ResponseEntity.noContent().build();
    }
}
