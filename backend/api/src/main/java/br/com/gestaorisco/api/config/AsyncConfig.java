package br.com.gestaorisco.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Liga o @Async. Usado no "esqueci a senha": o pedido é processado fora da
 * requisição, então a resposta sai no mesmo tempo exista ou não o e-mail
 * (o tempo de resposta não revela quem tem conta).
 * O tamanho do pool e da fila fica em spring.task.execution (application.yaml).
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
