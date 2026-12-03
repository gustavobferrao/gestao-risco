package br.com.gestaorisco.api.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.request.EnderecoRequest;
import br.com.gestaorisco.api.dto.request.PerguntasSegurancaRequest;
import br.com.gestaorisco.api.dto.response.EnderecoUsuarioResponse;
import br.com.gestaorisco.api.dto.response.PerguntasSegurancaResponse;
import br.com.gestaorisco.api.service.EnderecoUsuarioService;
import br.com.gestaorisco.api.service.PerguntaSegurancaService;
import br.com.gestaorisco.api.security.UsuarioLogado;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/usuarios/me")
@RequiredArgsConstructor
public class UsuarioController {

    private final EnderecoUsuarioService enderecoUsuarioService;
    private final PerguntaSegurancaService perguntaSegurancaService;

    // 200 com o endereço, ou 204 quando o usuário ainda não informou (não é erro)
    @GetMapping("/endereco")
    public ResponseEntity<EnderecoUsuarioResponse> endereco(@UsuarioLogado Integer usuarioId) {
        return enderecoUsuarioService.buscar(usuarioId)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    // cria ou troca (endereço completo ou só a cidade); exige o consentimento
    @PutMapping("/endereco")
    public EnderecoUsuarioResponse salvarEndereco(@RequestBody @Valid EnderecoRequest req,
                                                  @UsuarioLogado Integer usuarioId) {
        return enderecoUsuarioService.salvar(usuarioId, req);
    }

    // apaga o endereço e revoga o consentimento (direito do titular, LGPD)
    @DeleteMapping("/endereco")
    public ResponseEntity<Void> removerEndereco(@UsuarioLogado Integer usuarioId) {
        enderecoUsuarioService.remover(usuarioId);
        return ResponseEntity.noContent().build();
    }

    // perguntas de segurança do usuário (só o texto delas; respostas nunca saem da API)
    @GetMapping("/perguntas-seguranca")
    public PerguntasSegurancaResponse perguntasSeguranca(@UsuarioLogado Integer usuarioId) {
        return perguntaSegurancaService.situacao(usuarioId);
    }

    // cadastra ou troca as 3 perguntas; exige a senha atual
    @PutMapping("/perguntas-seguranca")
    public PerguntasSegurancaResponse salvarPerguntasSeguranca(@RequestBody @Valid PerguntasSegurancaRequest req,
                                                               @UsuarioLogado Integer usuarioId) {
        return perguntaSegurancaService.atualizar(usuarioId, req);
    }
}
