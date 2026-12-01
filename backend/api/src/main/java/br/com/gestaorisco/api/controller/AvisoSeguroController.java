package br.com.gestaorisco.api.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.gestaorisco.api.dto.request.AvisoSeguroRequest;
import br.com.gestaorisco.api.dto.response.AvisoSeguroResponse;
import br.com.gestaorisco.api.service.AvisoSeguroService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/avisos-seguro")
@RequiredArgsConstructor
public class AvisoSeguroController {

    private final AvisoSeguroService avisoSeguroService;

    // ---- morador ----

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AvisoSeguroResponse avisar(@RequestBody @Valid AvisoSeguroRequest req,
                                      @RequestHeader("X-Usuario-Id") Integer usuarioId) {
        return avisoSeguroService.avisar(req, usuarioId);
    }

    // aviso ainda válido do morador; 204 quando não há
    @GetMapping("/meu")
    public ResponseEntity<AvisoSeguroResponse> meu(@RequestHeader("X-Usuario-Id") Integer usuarioId) {
        return avisoSeguroService.meu(usuarioId)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desfazer(@PathVariable Integer id, @RequestHeader("X-Usuario-Id") Integer usuarioId) {
        avisoSeguroService.desfazer(id, usuarioId);
    }

    // ---- agente ----

    // avisos da cidade nas últimas horas (padrão 24)
    @GetMapping
    public List<AvisoSeguroResponse> daCidade(@RequestParam String ibge,
                                              @RequestParam(required = false) Integer horas,
                                              @RequestHeader("X-Usuario-Id") Integer usuarioId) {
        return avisoSeguroService.daCidade(ibge, horas, usuarioId);
    }
}
