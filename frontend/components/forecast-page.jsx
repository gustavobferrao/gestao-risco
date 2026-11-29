'use client'

import { useEffect, useState } from 'react'
import { CalendarClock, Info, MapPin, Megaphone, MessageCircleQuestion, TriangleAlert } from 'lucide-react'
import { SelectField } from '@/components/agent/fields'
import { Carregando, ErroApi } from '@/components/api-state'
import { ForecastDayCard } from '@/components/forecast-day-card'
import { ElNinoContextCard } from '@/components/el-nino-context-card'
import { EscolherCidade } from '@/components/localizacao-aviso'
import { localidadesService, previsaoService } from '@/lib/api/services'
import { fenomenoClimatico } from '@/lib/mock-data'
import { useApi } from '@/lib/api/use-api'
import {
  alertaPreventivoDoAviso,
  avisosDoDia,
  dataHoraAviso,
  hojeEmBrasilia,
  horaBrasilia,
  maisGrave,
  oQueSignifica,
  porGravidade,
  rotuloDia,
} from '@/lib/previsao'
import { severidades } from '@/lib/severity'
import { cn } from '@/lib/utils'

const CHAVE_CIDADE_AGENTE = 'safezone.agente.cidadePrevisao'
const nomeCidade = (c) => `${c.nome ?? c.cidade} (${c.uf})`

/** O agente não tem endereço: escolhe a cidade da previsão (fica guardada no navegador). */
function useCidadeDoAgente(ativo) {
  const req = useApi((signal) => (ativo ? localidadesService.atendidas({ signal }) : Promise.resolve([])), [ativo])
  const [ibge, setIbge] = useState(null)

  useEffect(() => {
    try {
      setIbge(localStorage.getItem(CHAVE_CIDADE_AGENTE))
    } catch {
      // sem armazenamento: usa a cidade padrão
    }
  }, [])

  const cidades = req.dados ?? []
  const padrao = cidades.find((c) => c.codigoIbge === '3303906') ?? cidades[0] // Petrópolis, a cidade piloto
  const atual = cidades.find((c) => c.codigoIbge === ibge) ?? padrao ?? null

  const escolher = (codigo) => {
    setIbge(codigo)
    try {
      localStorage.setItem(CHAVE_CIDADE_AGENTE, codigo)
    } catch {
      // vale só nesta visita
    }
  }
  return { req, cidades, cidade: atual && { nome: atual.nome, uf: atual.uf, codigoIbge: atual.codigoIbge }, escolher }
}

function FaixaAviso({ aviso }) {
  const sev = severidades[aviso.nivel] ?? severidades.info
  const { Icon } = sev
  return (
    <section
      aria-label={`Aviso do INMET: ${aviso.descricao}`}
      className={cn('flex flex-col gap-2 rounded-2xl border-l-8 p-4 text-ink sm:p-5', sev.suave)}
      style={{ borderColor: sev.cor }}
    >
      <p className="flex items-start gap-2 text-lg font-extrabold">
        <Icon className={cn('mt-0.5 size-6 shrink-0', sev.texto)} aria-hidden="true" />
        <span>
          {`Aviso do INMET: ${aviso.descricao}`}
          <span className="block text-sm font-bold uppercase tracking-wider text-ink2">{`${aviso.severidade} · ${sev.label}`}</span>
        </span>
      </p>
      <p className="flex items-center gap-2 text-base font-semibold">
        <CalendarClock className="size-5 shrink-0" aria-hidden="true" />
        {`De ${dataHoraAviso(aviso.inicio).texto} até ${dataHoraAviso(aviso.fim).texto}`}
      </p>
      {aviso.riscos?.map((r) => (
        <p key={r} className="text-base">
          {r}
        </p>
      ))}
      {aviso.instrucoes?.length > 0 && (
        <details className="text-base">
          <summary className="min-h-11 cursor-pointer py-2 font-bold underline underline-offset-4">O que fazer</summary>
          <ul className="ml-5 list-disc">
            {aviso.instrucoes.map((i) => (
              <li key={i}>{i}</li>
            ))}
          </ul>
        </details>
      )}
    </section>
  )
}

function ProximosAvisos({ avisos }) {
  if (avisos.length === 0) return null
  return (
    <section aria-labelledby="proximos-avisos" className="rounded-2xl border-2 border-line bg-surface p-4 text-ink">
      <h2 id="proximos-avisos" className="mb-2 flex items-center gap-2 text-lg font-extrabold">
        <TriangleAlert className="size-5" aria-hidden="true" />
        Próximos avisos do INMET
      </h2>
      <ul className="flex flex-col gap-1 text-base">
        {avisos.map((a) => (
          <li key={a.id}>
            <span className="font-bold">{a.descricao}</span>
            {` (${a.severidade}): de ${dataHoraAviso(a.inicio).texto} até ${dataHoraAviso(a.fim).texto}`}
          </li>
        ))}
      </ul>
    </section>
  )
}

function Rodape({ previsao, avisos }) {
  const desatualizado = previsao?.desatualizada || avisos?.desatualizada
  return (
    <div className="flex flex-col gap-1 text-sm text-ink2">
      {desatualizado && (
        <p role="status" className="flex items-center gap-2 font-semibold text-high-ink">
          <Info className="size-4 shrink-0" aria-hidden="true" />
          O INMET não respondeu agora. Mostrando os últimos dados recebidos.
        </p>
      )}
      <p>
        {'Fonte: '}
        <a href="https://portal.inmet.gov.br/" target="_blank" rel="noreferrer" className="font-semibold underline underline-offset-4">
          INMET
        </a>
        {previsao && ` · previsão atualizada às ${horaBrasilia(previsao.atualizadoEm)}`}
        {avisos && ` · avisos às ${horaBrasilia(avisos.atualizadoEm)}`}
      </p>
      <p>Em caso de emergência, siga sempre as orientações da Defesa Civil (telefone 199).</p>
    </div>
  )
}

function Previsao({ cidade, agente, onEmitirPreventivo }) {
  const ibge = cidade.codigoIbge
  const previsaoReq = useApi((signal) => previsaoService.previsao(ibge, { signal }), [ibge])
  const avisosReq = useApi((signal) => previsaoService.avisos(ibge, { signal }), [ibge])
  const hoje = hojeEmBrasilia()

  if (previsaoReq.carregando && !previsaoReq.dados) return <Carregando texto="Buscando a previsão do INMET…" />
  if (previsaoReq.erro && !previsaoReq.dados)
    return <ErroApi erro={previsaoReq.erro} onTentarNovamente={previsaoReq.recarregar} />

  const dias = previsaoReq.dados?.dias ?? []
  const avisos = avisosReq.dados?.avisos ?? []
  const emVigor = porGravidade(avisos.filter((a) => a.emVigor))
  const proximos = avisos.filter((a) => !a.emVigor)
  const paraAlerta = maisGrave(emVigor) ?? maisGrave(proximos)
  const nome = cidade.nome

  return (
    <>
      {emVigor.length > 0 && (
        <div className="flex flex-col gap-3" role="region" aria-label="Avisos em vigor">
          {emVigor.map((a) => (
            <FaixaAviso key={a.id} aviso={a} />
          ))}
        </div>
      )}
      {avisosReq.erro && !avisosReq.dados && (
        <p role="alert" className="text-base font-semibold text-crit-ink">
          Não foi possível carregar os avisos do INMET agora. A previsão abaixo continua valendo.
        </p>
      )}

      {dias.length === 0 ? (
        <p className="text-base text-ink2">O INMET não tem previsão para esta cidade agora.</p>
      ) : (
        <ol
          aria-label="Previsão diária"
          className="-mx-4 flex snap-x gap-3 overflow-x-auto px-4 pb-2 sm:mx-0 sm:px-0 lg:grid lg:grid-cols-5 lg:overflow-visible"
        >
          {dias.map((d) => (
            <ForecastDayCard
              key={d.data}
              dia={d}
              rotulo={rotuloDia(d, hoje)}
              destaque={d.data === hoje}
              aviso={maisGrave(avisosDoDia(avisos, d.data))}
            />
          ))}
        </ol>
      )}

      <ProximosAvisos avisos={proximos} />

      <section
        aria-labelledby="significado-titulo"
        className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-5 text-ink sm:p-6"
      >
        <div className="flex items-center gap-3">
          <span className="flex size-12 items-center justify-center rounded-xl bg-brand text-brand-fg">
            <MessageCircleQuestion className="size-6" aria-hidden="true" />
          </span>
          <h2 id="significado-titulo" className="text-2xl font-extrabold">
            O que isso significa
          </h2>
        </div>
        {oQueSignifica({ cidade: nome, avisos, dias, agente, hoje }).map((t) => (
          <p key={t} className="text-lg leading-relaxed">
            {t}
          </p>
        ))}

        {agente && paraAlerta && (
          <button
            type="button"
            onClick={() => onEmitirPreventivo(alertaPreventivoDoAviso(paraAlerta, nome))}
            className="flex min-h-14 items-center justify-center gap-2 rounded-xl bg-crit px-6 text-base font-extrabold text-white sm:self-start"
          >
            <Megaphone className="size-5" aria-hidden="true" />
            Emitir alerta preventivo com base no aviso do INMET
          </button>
        )}
      </section>

      <Rodape previsao={previsaoReq.dados} avisos={avisosReq.dados} />
    </>
  )
}

/**
 * Aba "Previsão do tempo": previsão de 5 dias e avisos do INMET para a cidade do usuário
 * (morador: a da localização; agente: a escolhida na tela).
 */
export function ForecastPage({ perfil = 'morador', localizacao, onEmitirPreventivo }) {
  const agente = perfil === 'agente'
  const doAgente = useCidadeDoAgente(agente)
  const cidade = agente ? doAgente.cidade : localizacao?.cidade

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-3">
        <div>
          <h1 className="text-3xl font-extrabold">Previsão do tempo</h1>
          {cidade && (
            <p className="mt-1 flex items-center gap-2 text-base text-ink2">
              <MapPin className="size-4 shrink-0" aria-hidden="true" />
              {`${nomeCidade(cidade)} · próximos 5 dias`}
            </p>
          )}
        </div>
        {agente && doAgente.cidades.length > 0 && (
          <SelectField
            id="previsao-cidade"
            label="Cidade"
            value={cidade?.codigoIbge ?? ''}
            onChange={(e) => doAgente.escolher(e.target.value)}
            options={doAgente.cidades.map((c) => ({ value: c.codigoIbge, label: nomeCidade(c) }))}
            className="max-w-sm"
          />
        )}
        {/* sem endereço nem cidade escolhida (por exemplo, só com GPS): a previsão precisa da cidade */}
        {!agente && localizacao && !cidade && localizacao.origem !== 'pendente' && (
          <EscolherCidade localizacao={localizacao} rotulo="Escolha a cidade da previsão" />
        )}
      </div>

      {/* contexto do fenômeno, com link para o portal de notícias */}
      <ElNinoContextCard fenomeno={fenomenoClimatico} />

      {agente && doAgente.req.erro && <ErroApi erro={doAgente.req.erro} onTentarNovamente={doAgente.req.recarregar} />}
      {cidade?.codigoIbge && <Previsao cidade={cidade} agente={agente} onEmitirPreventivo={onEmitirPreventivo} />}
    </div>
  )
}
