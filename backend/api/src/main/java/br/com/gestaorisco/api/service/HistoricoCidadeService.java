package br.com.gestaorisco.api.service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse;
import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse.Evento;
import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse.PorAno;
import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse.PorTipo;
import br.com.gestaorisco.api.dto.response.HistoricoCidadeResponse.Totais;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.DesastreHistorico;
import br.com.gestaorisco.api.model.Localidade;
import br.com.gestaorisco.api.repository.DesastreHistoricoRepository;
import br.com.gestaorisco.api.repository.LocalidadeRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HistoricoCidadeService {

    // período coberto pela base do Atlas carregada no script 07
    static final int ANO_INICIO = 1991;
    static final int ANO_FIM = 2025;
    static final String FONTE = "Atlas Digital de Desastres no Brasil (MIDR)";
    private static final int MAIORES = 5;

    private final LocalidadeRepository localidadeRepository;
    private final DesastreHistoricoRepository desastreRepository;

    public HistoricoCidadeResponse historico(String codigoIbge) {
        Localidade cidade = localidadeRepository.findByCodigoIbge(codigoIbge)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Cidade " + codigoIbge + " não encontrada."));
        if (!cidade.isAtendida())
            throw new RegraNegocioException("O SafeZone ainda não atende " + cidade.getNome() + ".");

        List<DesastreHistorico> registros = desastreRepository.findByLocalidadeIdOrderByDataEvento(cidade.getId());

        Soma total = new Soma();
        registros.forEach(total::somar);

        // ano em ordem crescente; tipo do mais frequente ao menos frequente
        Map<Integer, Soma> anos = agrupar(registros, d -> d.getDataEvento().getYear(), new TreeMap<>());
        Map<String, Soma> tipos = agrupar(registros, DesastreHistorico::getTipo, new LinkedHashMap<>());

        List<PorAno> porAno = anos.entrySet().stream()
            .map(e -> new PorAno(e.getKey(), e.getValue().eventos, e.getValue().mortos,
                e.getValue().desabrigados, e.getValue().desalojados))
            .toList();
        List<PorTipo> porTipo = tipos.entrySet().stream()
            .map(e -> new PorTipo(e.getKey(), e.getValue().eventos, e.getValue().mortos,
                e.getValue().desabrigados, e.getValue().desalojados))
            .sorted(Comparator.comparingInt(PorTipo::eventos).reversed().thenComparing(PorTipo::tipo))
            .toList();
        List<Evento> maiores = registros.stream()
            .filter(d -> atingidos(d) > 0)
            .sorted(Comparator.comparingInt(HistoricoCidadeService::atingidos).reversed()
                .thenComparing(DesastreHistorico::getDataEvento, Comparator.reverseOrder()))
            .limit(MAIORES)
            .map(d -> new Evento(d.getDataEvento(), d.getTipo(), d.getMortos(), d.getDesabrigados(), d.getDesalojados()))
            .toList();

        return new HistoricoCidadeResponse(cidade.getCodigoIbge(), cidade.getNome(), cidade.getUf(),
            ANO_INICIO, ANO_FIM, FONTE,
            new Totais(total.eventos, total.mortos, total.desabrigados, total.desalojados),
            porAno, porTipo, maiores);
    }

    // mortes pesam mais que desalojamento na ordem dos "maiores"
    private static int atingidos(DesastreHistorico d) {
        return d.getMortos() * 100 + d.getDesabrigados() + d.getDesalojados();
    }

    private static <K> Map<K, Soma> agrupar(List<DesastreHistorico> registros,
                                           Function<DesastreHistorico, K> chave, Map<K, Soma> destino) {
        registros.forEach(d -> destino.computeIfAbsent(chave.apply(d), k -> new Soma()).somar(d));
        return destino;
    }

    private static final class Soma {
        int eventos, mortos, desabrigados, desalojados;

        void somar(DesastreHistorico d) {
            eventos++;
            mortos += d.getMortos();
            desabrigados += d.getDesabrigados();
            desalojados += d.getDesalojados();
        }
    }
}
