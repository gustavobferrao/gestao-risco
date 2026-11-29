'use client'

import { useState } from 'react'
import { History } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { localidadesService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { cn } from '@/lib/utils'

const numero = (n) => Number(n ?? 0).toLocaleString('pt-BR')
const plural = (n, um, varios) => `${numero(n)} ${n === 1 ? um : varios}`

function dataCurta(iso) {
  const [a, m, d] = iso.split('-')
  return `${d}/${m}/${a}`
}

function resumoAno(a) {
  return `${a.ano}: ${plural(a.eventos, 'registro', 'registros')}, ${plural(a.mortos, 'morte', 'mortes')}, ${numero(a.desabrigados)} desabrigados, ${numero(a.desalojados)} desalojados`
}

function Totais({ totais }) {
  const itens = [
    ['Registros', totais.eventos],
    ['Mortes', totais.mortos],
    ['Desabrigados', totais.desabrigados],
    ['Desalojados', totais.desalojados],
  ]
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      {itens.map(([rotulo, valor]) => (
        <div key={rotulo} className="rounded-xl border-2 border-line bg-bg p-3">
          <dt className="text-sm font-bold uppercase tracking-wide text-ink2">{rotulo}</dt>
          <dd className="text-2xl font-extrabold">{numero(valor)}</dd>
        </div>
      ))}
    </dl>
  )
}

/** Uma barra por ano do período (anos sem registro ficam vazios). Passar o mouse ou focar mostra os números. */
function PorAno({ historico }) {
  const { anoInicio, anoFim, porAno } = historico
  const porChave = new Map(porAno.map((a) => [a.ano, a]))
  const anos = Array.from({ length: anoFim - anoInicio + 1 }, (_, i) => anoInicio + i)
  const maximo = Math.max(1, ...porAno.map((a) => a.eventos))
  const [ativo, setAtivo] = useState(null)
  const destaque = ativo && (porChave.get(ativo) ?? { ano: ativo, eventos: 0, mortos: 0, desabrigados: 0, desalojados: 0 })

  return (
    <figure className="flex flex-col gap-2">
      <figcaption className="text-base font-bold">Registros por ano</figcaption>
      <p aria-live="polite" className="min-h-6 text-sm text-ink2">
        {destaque ? resumoAno(destaque) : 'Passe o mouse ou toque numa barra para ver o ano.'}
      </p>
      <div className="flex h-32 items-end gap-0.5 border-b-2 border-line" onMouseLeave={() => setAtivo(null)}>
        {anos.map((ano) => {
          const a = porChave.get(ano)
          const altura = a ? Math.max(6, (a.eventos / maximo) * 100) : 0
          return (
            <button
              key={ano}
              type="button"
              aria-label={a ? resumoAno(a) : `${ano}: nenhum registro`}
              onMouseEnter={() => setAtivo(ano)}
              onFocus={() => setAtivo(ano)}
              onClick={() => setAtivo(ano)}
              className="group flex h-full min-w-0 flex-1 items-end focus-visible:outline-2 focus-visible:outline-offset-2"
            >
              <span
                className={cn(
                  'block w-full rounded-t-[4px] bg-brand transition-opacity',
                  ativo && ativo !== ano && 'opacity-40',
                )}
                style={{ height: `${altura}%` }}
              />
            </button>
          )
        })}
      </div>
      <div className="flex justify-between text-xs font-semibold text-ink2" aria-hidden="true">
        <span>{anoInicio}</span>
        <span>{Math.round((anoInicio + anoFim) / 2)}</span>
        <span>{anoFim}</span>
      </div>
    </figure>
  )
}

function PorTipo({ porTipo }) {
  const maximo = Math.max(1, ...porTipo.map((t) => t.eventos))
  return (
    <div className="flex flex-col gap-2">
      <h3 className="text-base font-bold">Por tipo</h3>
      <ul className="flex flex-col gap-2">
        {porTipo.map((t) => (
          <li key={t.tipo} className="grid grid-cols-[minmax(0,10rem)_1fr_auto] items-center gap-3 text-sm">
            <span className="truncate font-semibold" title={t.tipo}>
              {t.tipo}
            </span>
            <span className="h-3 rounded-r-[4px] bg-brand" style={{ width: `${(t.eventos / maximo) * 100}%` }} aria-hidden="true" />
            <span className="font-bold">{numero(t.eventos)}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function Maiores({ maiores }) {
  if (maiores.length === 0) return null
  return (
    <div className="flex flex-col gap-2">
      <h3 className="text-base font-bold">Os mais graves</h3>
      <ol className="flex flex-col gap-2">
        {maiores.map((e) => (
          <li key={`${e.data}-${e.tipo}`} className="rounded-xl bg-bg p-3 text-base">
            <span className="font-extrabold">{dataCurta(e.data)}</span> · {e.tipo}
            <span className="block text-sm text-ink2">
              {[
                e.mortos > 0 && plural(e.mortos, 'morte', 'mortes'),
                e.desabrigados > 0 && `${numero(e.desabrigados)} desabrigados`,
                e.desalojados > 0 && `${numero(e.desalojados)} desalojados`,
              ]
                .filter(Boolean)
                .join(' · ')}
            </span>
          </li>
        ))}
      </ol>
    </div>
  )
}

function Tabela({ porAno }) {
  return (
    <details className="text-sm">
      <summary className="min-h-11 cursor-pointer py-2 font-bold underline underline-offset-4">Ver os números por ano</summary>
      <div className="overflow-x-auto">
        <table className="mt-2 w-full text-left">
          <thead>
            <tr className="border-b-2 border-line">
              <th className="py-1 pr-3">Ano</th>
              <th className="py-1 pr-3">Registros</th>
              <th className="py-1 pr-3">Mortes</th>
              <th className="py-1 pr-3">Desabrigados</th>
              <th className="py-1">Desalojados</th>
            </tr>
          </thead>
          <tbody>
            {porAno.map((a) => (
              <tr key={a.ano} className="border-b border-line">
                <td className="py-1 pr-3 font-semibold">{a.ano}</td>
                <td className="py-1 pr-3">{numero(a.eventos)}</td>
                <td className="py-1 pr-3">{numero(a.mortos)}</td>
                <td className="py-1 pr-3">{numero(a.desabrigados)}</td>
                <td className="py-1">{numero(a.desalojados)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  )
}

/** Desastres já registrados na cidade (Atlas Digital de Desastres no Brasil). */
export function HistoricoCidade({ ibge }) {
  const req = useApi((signal) => localidadesService.historico(ibge, { signal }), [ibge])
  const h = req.dados

  return (
    <section
      aria-labelledby="historico-cidade-titulo"
      className="flex flex-col gap-5 rounded-2xl border-2 border-line bg-surface p-5 text-ink sm:p-6"
    >
      <div className="flex items-center gap-3">
        <span className="flex size-12 shrink-0 items-center justify-center rounded-xl bg-brand text-brand-fg">
          <History className="size-6" aria-hidden="true" />
        </span>
        <div>
          <h2 id="historico-cidade-titulo" className="text-2xl font-extrabold">
            {h ? `Desastres já registrados em ${h.cidade}` : 'Desastres já registrados'}
          </h2>
          {h && (
            <p className="text-sm text-ink2">
              Registros de {h.anoInicio} a {h.anoFim}, sem contar secas e incêndios. Fonte: {h.fonte}.
            </p>
          )}
        </div>
      </div>

      {req.carregando && !h && <Carregando texto="Buscando o histórico da cidade…" />}
      {req.erro && !h && <ErroApi erro={req.erro} onTentarNovamente={req.recarregar} />}

      {h && h.totais.eventos === 0 && (
        <p className="text-base text-ink2">Não há desastres registrados para esta cidade no período.</p>
      )}

      {h && h.totais.eventos > 0 && (
        <>
          <Totais totais={h.totais} />
          <PorAno historico={h} />
          <div className="grid gap-6 md:grid-cols-2">
            <PorTipo porTipo={h.porTipo} />
            <Maiores maiores={h.maiores} />
          </div>
          <Tabela porAno={h.porAno} />
        </>
      )}
    </section>
  )
}
