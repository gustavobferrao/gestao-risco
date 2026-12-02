package br.com.gestaorisco.api.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Id do usuário logado, tirado do token do SafeZone (claim sub).
 * Uso no controller: {@code @UsuarioLogado Integer usuarioId}.
 * Em rotas públicas, use {@code @UsuarioLogado(obrigatorio = false)}: chega null sem token.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface UsuarioLogado {

    /** false: sem token, o parâmetro chega null em vez de dar 401. */
    boolean obrigatorio() default true;
}
