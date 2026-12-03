package br.com.gestaorisco.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.request.CadastroRequest;
import br.com.gestaorisco.api.dto.request.EsqueciSenhaRequest;
import br.com.gestaorisco.api.dto.request.RedefinirSenhaRequest;
import br.com.gestaorisco.api.dto.request.LoginRequest;
import br.com.gestaorisco.api.dto.request.GoogleLoginRequest;
import br.com.gestaorisco.api.dto.response.MensagemResponse;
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

    static final String PEDIDO_RECEBIDO =
        "Se este e-mail tiver conta no SafeZone, você vai receber um link para criar uma nova senha em alguns minutos.";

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

    // "esqueci a senha": responde sempre igual (202), exista ou não a conta.
    // O envio roda em segundo plano, então o tempo de resposta também não muda.
    @PostMapping("/esqueci-senha")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MensagemResponse esqueciSenha(@RequestBody @Valid EsqueciSenhaRequest req) {
        recuperacaoSenhaService.solicitar(req.email());
        return new MensagemResponse(PEDIDO_RECEBIDO);
    }

    // troca a senha com o token do link do e-mail (uso único, vence em 30 min)
    @PostMapping("/redefinir-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redefinirSenha(@RequestBody @Valid RedefinirSenhaRequest req) {
        recuperacaoSenhaService.redefinir(req.token(), req.novaSenha());
    }
}
