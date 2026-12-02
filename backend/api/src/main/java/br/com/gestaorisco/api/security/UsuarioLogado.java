package br.com.gestaorisco.api.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Id do usuário logado, tirado do token do SafeZone (claim sub).
 * Uso no controller: {@code @UsuarioLogado Integer usuarioId}.
 * Só vale em rotas autenticadas (SecurityConfig).
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface UsuarioLogado {
}
