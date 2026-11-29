package br.com.gestaorisco.api.serviceTest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.DesastreHistorico;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.repository.DesastreHistoricoRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import br.com.gestaorisco.api.service.HistoricoCidadeService;

@ExtendWith(MockitoExtension.class)
class HistoricoCidadeServiceTest {

    @Mock LocalidadeRepository localidadeRepository;
    @Mock DesastreHistoricoRepository desastreRepository;

    @InjectMocks HistoricoCidadeService service;

    private static Localidade petropolis(boolean atendida) {
        Localidade l = new Localidade();
        l.setId(8);
        l.setNome("Petrópolis");
        l.setUf("RJ");
        l.setCodigoIbge("3303906");
        l.setAtendida(atendida);
        return l;
    }

    private static DesastreHistorico d(String data, String tipo, int mortos, int desabrigados, int desalojados) {
        DesastreHistorico h = new DesastreHistorico();
        h.setDataEvento(LocalDate.parse(data));
        h.setTipo(tipo);
        h.setMortos(mortos);
        h.setDesabrigados(desabrigados);
        h.setDesalojados(desalojados);
        return h;
    }

    @Test
    void historico_agregaPorAnoTipoETotais() {
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(petropolis(true)));
        when(desastreRepository.findByLocalidadeIdOrderByDataEvento(8)).thenReturn(List.of(
            d("2011-01-04", "Enxurradas", 3, 0, 0),
            d("2011-01-12", "Enxurradas", 68, 2800, 6341),
            d("2022-02-15", "Chuvas Intensas", 235, 2542, 9225),
            d("2022-03-20", "Chuvas Intensas", 7, 1167, 240),
            d("2024-01-22", "Movimento de Massa", 0, 0, 250),
            d("2015-02-09", "Enxurradas", 0, 0, 0)));

        HistoricoCidadeResponse r = service.historico("3303906");

        assertThat(r.cidade()).isEqualTo("Petrópolis");
        assertThat(r.anoInicio()).isEqualTo(1991);
        assertThat(r.anoFim()).isEqualTo(2025);
        assertThat(r.totais()).isEqualTo(new HistoricoCidadeResponse.Totais(6, 313, 6509, 16056));
        // anos em ordem crescente, só os que têm registro
        assertThat(r.porAno()).extracting(HistoricoCidadeResponse.PorAno::ano).containsExactly(2011, 2015, 2022, 2024);
        assertThat(r.porAno().get(0).mortos()).isEqualTo(71);
        // tipo mais frequente primeiro
        assertThat(r.porTipo()).extracting(HistoricoCidadeResponse.PorTipo::tipo)
            .containsExactly("Enxurradas", "Chuvas Intensas", "Movimento de Massa");
        // maiores: mortes pesam mais; registro sem atingidos fica de fora
        assertThat(r.maiores()).extracting(HistoricoCidadeResponse.Evento::data)
            .containsExactly(LocalDate.parse("2022-02-15"), LocalDate.parse("2011-01-12"),
                LocalDate.parse("2022-03-20"), LocalDate.parse("2011-01-04"), LocalDate.parse("2024-01-22"));
    }

    @Test
    void historico_semRegistros_devolveListasVazias() {
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(petropolis(true)));
        when(desastreRepository.findByLocalidadeIdOrderByDataEvento(8)).thenReturn(List.of());

        HistoricoCidadeResponse r = service.historico("3303906");

        assertThat(r.totais().eventos()).isZero();
        assertThat(r.porAno()).isEmpty();
        assertThat(r.maiores()).isEmpty();
    }

    @Test
    void historico_cidadeInexistente_lanca404() {
        when(localidadeRepository.findByCodigoIbge("9999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.historico("9999999")).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void historico_cidadeNaoAtendida_lancaRegraNegocio() {
        when(localidadeRepository.findByCodigoIbge("3303906")).thenReturn(Optional.of(petropolis(false)));

        assertThatThrownBy(() -> service.historico("3303906")).isInstanceOf(RegraNegocioException.class);
        verifyNoInteractions(desastreRepository);
    }
}
