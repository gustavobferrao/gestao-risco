package br.com.gestaorisco.api.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.response.SimulacaoResponse;
import br.com.gestaorisco.api.dto.response.UsuarioResponse;
import br.com.gestaorisco.api.security.UsuarioLogado;
import br.com.gestaorisco.api.service.SimulacaoService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/simulacao")
@RequiredArgsConstructor
public class SimulacaoController {

    private final SimulacaoService simulacaoService;

    // está acontecendo? onde fica o local da simulação?
    @GetMapping
    public SimulacaoResponse configuracao() {
        return simulacaoService.configuracao();
    }

    // "Entrar na simulação": devolve o usuário com modoSimulacao = true
    @PutMapping("/participacao")
    public UsuarioResponse entrar(@UsuarioLogado Integer usuarioId) {
        return simulacaoService.entrar(usuarioId);
    }

    // "Sair da simulação": volta ao app normal
    @DeleteMapping("/participacao")
    public UsuarioResponse sair(@UsuarioLogado Integer usuarioId) {
        return simulacaoService.sair(usuarioId);
    }
}
