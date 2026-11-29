package br.com.gestaorisco.api.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.gestaorisco.api.dto.response.AvisosMeteorologicosResponse;
import br.com.gestaorisco.api.dto.response.PrevisaoResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.ServicoExternoIndisponivelException;
import br.com.gestaorisco.api.integracao.InmetClient;
import br.com.gestaorisco.api.integracao.InmetClient.AvisoInmet;
import br.com.gestaorisco.api.integracao.InmetClient.AvisosAtivos;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.repository.LocalidadeRepository;

class PrevisaoServiceTest {

    static final String PETROPOLIS = "3303906";

    /** Relógio que o teste pode adiantar, para conferir o cache. */
    static class RelogioAjustavel extends Clock {
        Instant agora;
        RelogioAjustavel(Instant agora) { this.agora = agora; }
        void avancar(Duration d) { agora = agora.plus(d); }
        @Override public ZoneId getZone() { return PrevisaoService.BRASILIA; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    InmetClient inmet;
    LocalidadeRepository localidades;
    RelogioAjustavel relogio;
    PrevisaoService service;

    @BeforeEach
    void setUp() {
        inmet = mock(InmetClient.class);
        localidades = mock(LocalidadeRepository.class);
        // 29/11/2026 15:00 em Brasília
        relogio = new RelogioAjustavel(LocalDateTime.of(2026, 11, 29, 15, 0).atZone(PrevisaoService.BRASILIA).toInstant());
        service = new PrevisaoService(inmet, localidades, relogio);

        Localidade p = new Localidade();
        p.setNome("Petrópolis");
        p.setUf("RJ");
        p.setCodigoIbge(PETROPOLIS);
        when(localidades.findByCodigoIbge(PETROPOLIS)).thenReturn(Optional.of(p));
        when(localidades.findByCodigoIbge("9999999")).thenReturn(Optional.empty());
    }

    // ------------------------------------------------------------ previsão

    static Map<String, Object> periodo(String resumo, int min, int max, String vento) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("resumo", resumo);
        m.put("temp_min", min);
        m.put("temp_max", max);
        m.put("umidade_min", 75);
        m.put("umidade_max", 100);
        m.put("dir_vento", vento);
        m.put("int_vento", "Fracos");
        m.put("dia_semana", "Domingo");
        return m;
    }

    /** Formato real do INMET: 2 dias por período e os demais com os campos direto no dia. */
    static Map<String, Map<String, Object>> previsaoInmet() {
        Map<String, Map<String, Object>> r = new LinkedHashMap<>();
        Map<String, Object> hoje = new LinkedHashMap<>();
        hoje.put("manha", periodo("Muitas nuvens com possibilidade de chuva isolada", 17, 21, "S-NW"));
        hoje.put("tarde", periodo("Muitas nuvens com pancadas de chuva e trovoadas", 18, 23, "SE-S"));
        hoje.put("noite", periodo("Muitas nuvens", 16, 19, "S"));
        r.put("29/11/2026", hoje);
        Map<String, Object> depois = periodo("Poucas nuvens", 15, 26, "N-NE");
        depois.put("temp_min", "15"); // às vezes número vem como texto
        r.put("01/12/2026", depois);
        r.put("30/11/2026", Map.of("manha", Map.of(), "tarde", Map.of(), "noite", Map.of())); // sem dados
        return r;
    }

    @Test
    void previsao_normalizaDiasEPeriodos() {
        when(inmet.previsao(PETROPOLIS)).thenReturn(previsaoInmet());

        PrevisaoResponse r = service.previsao(PETROPOLIS);

        assertThat(r.cidade()).isEqualTo("Petrópolis");
        assertThat(r.uf()).isEqualTo("RJ");
        assertThat(r.fonte()).isEqualTo("INMET");
        assertThat(r.desatualizada()).isFalse();
        assertThat(r.atualizadoEm()).isEqualTo(relogio.instant());
        assertThat(r.dias()).extracting(PrevisaoResponse.Dia::data)
            .containsExactly(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 1)); // dia vazio some, ordem por data

        PrevisaoResponse.Dia hoje = r.dias().get(0);
        assertThat(hoje.condicao()).isEqualTo("tempestade"); // pior período do dia
        assertThat(hoje.resumo()).isEqualTo("Muitas nuvens com pancadas de chuva e trovoadas");
        assertThat(hoje.ventoDirecao()).isEqualTo("SE-S");
        assertThat(hoje.tempMin()).isEqualTo(16);
        assertThat(hoje.tempMax()).isEqualTo(23);
        assertThat(hoje.periodos()).extracting(PrevisaoResponse.Periodo::periodo).containsExactly("manha", "tarde", "noite");
        assertThat(hoje.periodos()).extracting(PrevisaoResponse.Periodo::condicao).containsExactly("chuva", "tempestade", "nublado");

        PrevisaoResponse.Dia depois = r.dias().get(1);
        assertThat(depois.condicao()).isEqualTo("sol");
        assertThat(depois.tempMin()).isEqualTo(15);
        assertThat(depois.tempMax()).isEqualTo(26);
        assertThat(depois.periodos()).isEmpty();
    }

    @Test
    void condicao_classificaResumosDoInmet() {
        assertThat(PrevisaoService.condicao("Muitas nuvens com pancadas de chuva e trovoadas isoladas")).isEqualTo("tempestade");
        assertThat(PrevisaoService.condicao("Nublado com chuva forte")).isEqualTo("chuva-forte");
        assertThat(PrevisaoService.condicao("Muitas nuvens com possibilidade de chuva isolada")).isEqualTo("chuva");
        assertThat(PrevisaoService.condicao("Muitas nuvens com nevoeiros isolados")).isEqualTo("nublado"); // "isolados" não é sol
        assertThat(PrevisaoService.condicao("Poucas nuvens")).isEqualTo("sol");
        assertThat(PrevisaoService.condicao("Céu claro")).isEqualTo("sol");
        assertThat(PrevisaoService.condicao(null)).isEqualTo("nublado");
    }

    @Test
    void previsao_usaCacheDeUmaHora() {
        when(inmet.previsao(PETROPOLIS)).thenReturn(previsaoInmet());

        service.previsao(PETROPOLIS);
        relogio.avancar(Duration.ofMinutes(59));
        service.previsao(PETROPOLIS);
        verify(inmet, times(1)).previsao(PETROPOLIS);

        relogio.avancar(Duration.ofMinutes(2));
        service.previsao(PETROPOLIS);
        verify(inmet, times(2)).previsao(PETROPOLIS);
    }

    @Test
    void previsao_inmetFora_devolveUltimaBoaComoDesatualizada() {
        Instant primeira = relogio.instant();
        when(inmet.previsao(PETROPOLIS))
            .thenReturn(previsaoInmet())
            .thenThrow(new ServicoExternoIndisponivelException("INMET fora", null));

        service.previsao(PETROPOLIS);
        relogio.avancar(Duration.ofHours(2));
        PrevisaoResponse r = service.previsao(PETROPOLIS);

        assertThat(r.desatualizada()).isTrue();
        assertThat(r.atualizadoEm()).isEqualTo(primeira);
        assertThat(r.dias()).hasSize(2);

        // logo em seguida não tenta de novo (evita esperar o timeout a cada tela)
        relogio.avancar(Duration.ofSeconds(30));
        service.previsao(PETROPOLIS);
        verify(inmet, times(2)).previsao(PETROPOLIS);
    }

    @Test
    void previsao_inmetForaSemCache_repassa503() {
        when(inmet.previsao(PETROPOLIS)).thenThrow(new ServicoExternoIndisponivelException("INMET fora", null));

        assertThatThrownBy(() -> service.previsao(PETROPOLIS)).isInstanceOf(ServicoExternoIndisponivelException.class);
    }

    @Test
    void previsao_cidadeDesconhecida_404SemChamarInmet() {
        assertThatThrownBy(() -> service.previsao("9999999")).isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(inmet);
    }

    // ------------------------------------------------------------ avisos

    static AvisoInmet aviso(long id, String descricao, String severidade, String inicio, String fim, String geocodes) {
        return new AvisoInmet(id, descricao, severidade, inicio, fim, geocodes,
            "{\"type\":\"Polygon\",\"coordinates\":[[[-43.3,-23.1],[-41.9,-23.1],[-41.9,-21.0],[-43.3,-23.1]]]}",
            "#FFA500", false, List.of("Risco de alagamentos e deslizamentos."), List.of("Evite enfrentar o mau tempo. ", " "));
    }

    @Test
    void avisos_filtraPelaCidadeJuntaHojeEFuturoEConverteNivel() {
        AvisoInmet acumulado = aviso(56536, "Acumulado de Chuva", "Perigo", "2026-11-29 09:05", "2026-11-30 09:00", "3303401," + PETROPOLIS);
        when(inmet.avisosAtivos()).thenReturn(new AvisosAtivos(
            List.of(
                aviso(56535, "Chuvas Intensas", "Perigo Potencial", "2026-11-29 09:00", "2026-11-29 23:59", PETROPOLIS),
                aviso(56539, "Baixa Umidade", "Perigo Potencial", "2026-11-29 09:15", "2026-11-29 22:00", "3100203"),
                acumulado),
            List.of(
                acumulado, // repetido em "futuro": aparece uma vez só
                aviso(56545, "Tempestade", "Grande Perigo", "2026-12-01 00:00", "2026-12-01 23:59", "3550308," + PETROPOLIS),
                aviso(56500, "Chuvas Intensas", "Perigo", "2026-11-28 00:00", "2026-11-29 12:00", PETROPOLIS)))); // já acabou

        AvisosMeteorologicosResponse r = service.avisos(PETROPOLIS);

        assertThat(r.avisos()).extracting(AvisosMeteorologicosResponse.Aviso::id).containsExactly(56535L, 56536L, 56545L);
        assertThat(r.avisos()).extracting(AvisosMeteorologicosResponse.Aviso::nivel).containsExactly("medio", "alto", "critico");
        assertThat(r.avisos()).extracting(AvisosMeteorologicosResponse.Aviso::emVigor).containsExactly(true, true, false);
        var primeiro = r.avisos().get(0);
        assertThat(primeiro.inicio()).isEqualTo(LocalDateTime.of(2026, 11, 29, 9, 0));
        assertThat(primeiro.instrucoes()).containsExactly("Evite enfrentar o mau tempo.");
        assertThat(primeiro.poligonoGeoJson()).contains("Polygon");
    }

    @Test
    void avisos_umaChamadaAoInmetServeTodasAsCidades() {
        when(inmet.avisosAtivos()).thenReturn(new AvisosAtivos(List.of(), List.of()));

        assertThat(service.avisos(PETROPOLIS).avisos()).isEmpty();
        service.avisos(PETROPOLIS);
        verify(inmet, times(1)).avisosAtivos();

        relogio.avancar(Duration.ofMinutes(11));
        service.avisos(PETROPOLIS);
        verify(inmet, times(2)).avisosAtivos();
    }

    @Test
    void nivel_converteEscalaDoInmet() {
        assertThat(PrevisaoService.nivel("Perigo Potencial")).isEqualTo("medio");
        assertThat(PrevisaoService.nivel("Perigo")).isEqualTo("alto");
        assertThat(PrevisaoService.nivel("Grande Perigo")).isEqualTo("critico");
        assertThat(PrevisaoService.nivel(null)).isEqualTo("info");
    }
}
