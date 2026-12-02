package br.com.gestaorisco.api.security;

import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import br.com.gestaorisco.api.exception.CredenciaisInvalidasException;

/** Preenche os parâmetros {@link UsuarioLogado} com o id que está no token. */
public class UsuarioLogadoArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(UsuarioLogado.class)
            && Integer.class.equals(parameter.getParameterType());
    }

    @Override
    public Integer resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                   NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken token)) {
            UsuarioLogado anotacao = parameter.getParameterAnnotation(UsuarioLogado.class);
            if (anotacao != null && !anotacao.obrigatorio())
                return null; // rota pública sem token
            throw new CredenciaisInvalidasException("Sessão inválida ou expirada. Entre novamente.");
        }
        try {
            return Integer.valueOf(token.getName()); // getName() = claim sub
        } catch (NumberFormatException e) {
            throw new CredenciaisInvalidasException("Sessão inválida ou expirada. Entre novamente.");
        }
    }
}
