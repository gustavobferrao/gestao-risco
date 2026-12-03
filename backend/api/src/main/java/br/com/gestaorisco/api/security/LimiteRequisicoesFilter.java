package br.com.gestaorisco.api.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import br.com.gestaorisco.api.exception.MuitasTentativasException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limite de requisições por IP (balde de fichas em memória). Rotas de login,
 * cadastro e recuperação de senha têm limite bem menor que o resto da API.
 * Estourou: 429 com mensagem genérica e o cabeçalho Retry-After.
 *
 * Roda dentro da cadeia do Spring Security, logo depois do CORS, para o 429
 * chegar ao navegador com os cabeçalhos de CORS (senão o front só veria "falha de rede").
 *
 * IP do cliente: no Render há Cloudflare na frente, que grava o IP real em
 * True-Client-IP / CF-Connecting-IP. X-Forwarded-For não é usado porque o cliente
 * pode forjar o começo dele. Sem esses cabeçalhos (rodando local), usa o IP da conexão.
 */
public class LimiteRequisicoesFilter extends OncePerRequestFilter {

    /** Uma regra: quem casa com o prefixo (e o método, se houver) pode fazer {@code capacidade} chamadas a cada {@code segundos}. */
    public record Regra(String nome, String metodo, String prefixo, int capacidade, long segundos) {

        boolean casa(HttpServletRequest req) {
            return (metodo == null || metodo.equalsIgnoreCase(req.getMethod()))
                && req.getRequestURI().startsWith(prefixo);
        }
    }

    private static final List<String> CABECALHOS_IP = List.of("True-Client-IP", "CF-Connecting-IP");
    private static final int LIMPAR_ACIMA_DE = 20_000;

    private final List<Regra> regras;
    private final Clock relogio;
    private final Map<String, Balde> baldes = new ConcurrentHashMap<>();

    public LimiteRequisicoesFilter(List<Regra> regras, Clock relogio) {
        this.regras = List.copyOf(regras);
        this.relogio = relogio;
    }

    /** Limites padrão do SafeZone. */
    public static List<Regra> regrasPadrao(int geralPorMinuto) {
        return List.of(
            new Regra("login", "POST", "/api/auth/login", 10, 60),
            new Regra("google", "POST", "/api/auth/google", 10, 60),
            new Regra("cadastro", "POST", "/api/auth/cadastro", 5, 15 * 60),
            new Regra("recuperacao", "POST", "/api/auth/recuperacao", 10, 15 * 60),
            new Regra("agentes", "POST", "/api/agentes", 20, 15 * 60),
            new Regra("geral", null, "/api/", geralPorMinuto, 60));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HttpMethod.OPTIONS.matches(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Regra regra = regras.stream().filter(r -> r.casa(req)).findFirst().orElse(null);
        if (regra != null) {
            long agora = relogio.millis();
            if (baldes.size() > LIMPAR_ACIMA_DE)
                baldes.entrySet().removeIf(e -> e.getValue().cheio(agora));
            Balde balde = baldes.computeIfAbsent(regra.nome() + '|' + ipDoCliente(req), k -> new Balde(regra, agora));
            long espera = balde.consumir(agora);
            if (espera > 0) {
                responder429(res, espera);
                return;
            }
        }
        chain.doFilter(req, res);
    }

    static String ipDoCliente(HttpServletRequest req) {
        for (String cabecalho : CABECALHOS_IP) {
            String valor = req.getHeader(cabecalho);
            if (valor != null && !valor.isBlank())
                return valor.trim();
        }
        return req.getRemoteAddr();
    }

    private static void responder429(HttpServletResponse res, long segundos) throws IOException {
        res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        res.setHeader("Retry-After", String.valueOf(segundos));
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("""
            {"type":"about:blank","title":"Too Many Requests","status":429,"detail":"%s"}"""
            .formatted(MuitasTentativasException.MENSAGEM));
    }

    /** Balde de fichas: enche aos poucos até a capacidade; cada chamada gasta uma. */
    private static final class Balde {
        private final int capacidade;
        private final double fichasPorMs;
        private double fichas;
        private long ultimo;

        Balde(Regra regra, long agora) {
            this.capacidade = regra.capacidade();
            this.fichasPorMs = regra.capacidade() / (regra.segundos() * 1000.0);
            this.fichas = regra.capacidade();
            this.ultimo = agora;
        }

        /** 0 = liberado; senão, segundos até ter uma ficha. */
        synchronized long consumir(long agora) {
            encher(agora);
            if (fichas >= 1) {
                fichas -= 1;
                return 0;
            }
            return (long) Math.ceil((1 - fichas) / fichasPorMs / 1000.0);
        }

        synchronized boolean cheio(long agora) {
            encher(agora);
            return fichas >= capacidade;
        }

        private void encher(long agora) {
            fichas = Math.min(capacidade, fichas + (agora - ultimo) * fichasPorMs);
            ultimo = agora;
        }
    }
}
