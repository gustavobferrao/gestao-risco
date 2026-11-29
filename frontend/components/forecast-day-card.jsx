import { Cloud, CloudLightning, CloudRain, CloudRainWind, CloudSun, Droplets, Wind } from 'lucide-react'
import { AlertBadge } from '@/components/alert-badge'
import { diaMes } from '@/lib/previsao'
import { cn } from '@/lib/utils'

export const iconesCondicao = {
  tempestade: CloudLightning,
  'chuva-forte': CloudRainWind,
  chuva: CloudRain,
  nublado: Cloud,
  sol: CloudSun,
}

const nomesPeriodo = { manha: 'Manhã', tarde: 'Tarde', noite: 'Noite' }

const graus = (v) => (v == null ? '–' : `${v}°`)

/** Um dia da previsão do INMET. `aviso` = o aviso mais grave que cobre o dia, se houver. */
export function ForecastDayCard({ dia, rotulo, destaque, aviso }) {
  const Icon = iconesCondicao[dia.condicao] ?? Cloud

  return (
    <li
      className={cn(
        'relative flex w-60 shrink-0 snap-start flex-col gap-3 rounded-2xl border-2 bg-surface p-4 text-ink lg:w-auto lg:min-w-0',
        destaque ? 'border-brand' : 'border-line',
      )}
    >
      <div>
        <p className="text-xl font-extrabold">{rotulo}</p>
        <p className="text-sm font-semibold text-ink2">{diaMes(dia.data)}</p>
      </div>
      <div className="flex items-start gap-2">
        <Icon className="size-10 shrink-0 text-info" aria-hidden="true" />
        <p className="text-base font-semibold leading-tight">{dia.resumo}</p>
      </div>
      <p className="text-2xl font-extrabold">
        <span className="sr-only">Mínima </span>
        {graus(dia.tempMin)}
        <span className="mx-1 text-base font-bold text-ink2" aria-hidden="true">
          /
        </span>
        <span className="sr-only">, máxima </span>
        {graus(dia.tempMax)}
      </p>
      {aviso ? (
        <AlertBadge nivel={aviso.nivel} rotulo={aviso.descricao.toUpperCase()} className="self-start" />
      ) : (
        <AlertBadge nivel="seguro" rotulo="SEM AVISO" className="self-start" />
      )}
      <dl className="flex flex-col gap-1 text-sm text-ink2">
        {dia.umidadeMax != null && (
          <div className="flex items-center gap-1.5">
            <Droplets className="size-4 shrink-0" aria-hidden="true" />
            <dt className="sr-only">Umidade</dt>
            <dd>{`Umidade ${dia.umidadeMin ?? '–'}% a ${dia.umidadeMax}%`}</dd>
          </div>
        )}
        {dia.ventoIntensidade && (
          <div className="flex items-center gap-1.5">
            <Wind className="size-4 shrink-0" aria-hidden="true" />
            <dt className="sr-only">Vento</dt>
            <dd>{`Ventos ${dia.ventoIntensidade.toLowerCase()}${dia.ventoDirecao ? ` (${dia.ventoDirecao})` : ''}`}</dd>
          </div>
        )}
      </dl>
      {dia.periodos?.length > 0 && (
        <ul aria-label="Por período" className="flex flex-col gap-1 border-t-2 border-line pt-2 text-sm">
          {dia.periodos.map((p) => {
            const P = iconesCondicao[p.condicao] ?? Cloud
            return (
              <li key={p.periodo} className="flex items-center gap-2">
                <P className="size-4 shrink-0 text-info" aria-hidden="true" />
                <span className="w-14 font-bold">{nomesPeriodo[p.periodo]}</span>
                <span className="text-ink2">{`${graus(p.tempMin)} / ${graus(p.tempMax)}`}</span>
                <span className="sr-only">{p.resumo}</span>
              </li>
            )
          })}
        </ul>
      )}
    </li>
  )
}
