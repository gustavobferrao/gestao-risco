package br.com.gestaorisco.api.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import br.com.gestaorisco.api.security.UsuarioLogadoArgumentResolver;

// CORS fica no SecurityConfig: precisa responder ao preflight antes da autenticação
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UsuarioLogadoArgumentResolver());
    }
}
