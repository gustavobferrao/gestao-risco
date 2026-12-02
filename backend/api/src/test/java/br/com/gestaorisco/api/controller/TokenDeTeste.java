package br.com.gestaorisco.api.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Requisição autenticada nos testes de controller: token do SafeZone com sub = id do usuário. */
final class TokenDeTeste {

    /** Detalhe do 401 quando falta o token (SecurityConfig). */
    static final String SESSAO_INVALIDA = "Sessão inválida ou expirada. Entre novamente.";

    private TokenDeTeste() {
    }

    static RequestPostProcessor logado(int usuarioId) {
        return jwt().jwt(j -> j.subject(String.valueOf(usuarioId)));
    }
}
