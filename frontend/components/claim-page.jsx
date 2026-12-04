'use client'

import { useState } from 'react'
import { Check, CircleCheck, Clock, LifeBuoy, Siren, CircleX } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { ChegadaAbrigo } from '@/components/chegada-abrigo'
import { cn } from '@/lib/utils'
import { usePrefs } from '@/lib/prefs-context'
import { etapasChamado } from '@/lib/mock-data'

function Etapa({ etapa, indice, atual, horario, ultima }) {
  const { t } = usePrefs()
  const concluida = indice < atual || (indice === atual && indice === etapasChamado.length - 1)
  const emCurso = indice === atual && !concluida

  return (
    <li className="relative flex gap-4 pb-8 last:pb-0" aria-current={emCurso ? 'step' : undefined}>
      {!ultima && (
        <span
          aria-hidden="true"
          className={cn(
            'absolute left-5 top-11 h-[calc(100%-2.75rem)] w-0.5 -translate-x-1/2',
            indice < atual ? 'bg-safe' : 'border-l-2 border-dashed border-line-strong',
          )}
        />
      )}
      <span
        className={cn(
          'z-10 flex size-10 shrink-0 items-center justify-center rounded-full border-2',
          concluida && 'border-safe bg-safe text-white',
          emCurso && 'border-brand bg-brand text-brand-fg ring-4 ring-brand-soft',
          !concluida && !emCurso && 'border-dashed border-line-strong bg-surface text-ink2',
        )}
      >
        {concluida ? (
          <Check className="size-5" aria-hidden="true" />
        ) : emCurso ? (
          <Clock className="size-5" aria-hidden="true" />
        ) : (
          <span className="text-sm font-bold">{indice + 1}</span>
        )}
      </span>
      <div className="min-w-0 flex-1 pt-1">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <p className="text-lg font-extrabold">{t(`claim.step.${etapa.id}`)}</p>
          <span
            className={cn(
              'rounded-md px-2 py-0.5 text-xs font-extrabold tracking-wider',
              concluida && 'bg-safe-soft text-safe-ink',
              emCurso && 'bg-info-soft text-info-ink',
              !concluida && !emCurso && 'bg-bg text-ink2',
            )}
          >
            {concluida ? t('claim.badgeDone') : emCurso ? t('claim.badgeNow') : t('claim.badgePending')}
          </span>
        </div>
        <p className="text-base text-ink2">{t(`claim.step.${etapa.id}.desc`)}</p>
        <p className="mt-0.5 text-sm font-semibold text-ink2">
          {horario ? t('claim.at', { time: horario }) : t('claim.soon')}
        </p>
      </div>
    </li>
  )
}

function SemChamado({ onAbrirSOS }) {
  const { t } = usePrefs()
  return (
    <div className="mx-auto flex max-w-xl flex-col items-center gap-4 rounded-2xl border-2 border-line bg-surface p-8 text-center text-ink">
      <LifeBuoy className="size-14 text-info" aria-hidden="true" />
      <h1 className="text-2xl font-extrabold">{t('claim.noneTitle')}</h1>
      <p className="text-base text-ink2">{t('claim.noneDesc')}</p>
      <BotaoPedirAjuda onClick={onAbrirSOS}>{t('claim.askHelp')}</BotaoPedirAjuda>
    </div>
  )
}

function BotaoPedirAjuda({ onClick, children }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex min-h-14 items-center gap-2 self-center rounded-xl bg-[#DC2626] px-6 text-lg font-extrabold text-white"
    >
      <Siren className="size-6" aria-hidden="true" />
      {children}
    </button>
  )
}

/** Situação final de um pedido encerrado (concluído ou cancelado). */
function Encerrado({ chamado, onAbrirSOS }) {
  const { t } = usePrefs()
  const cancelado = chamado.status === 'cancelado'
  return (
    <div
      role="status"
      className={cn(
        'flex flex-col gap-3 rounded-2xl border-2 p-4 sm:p-6',
        cancelado ? 'border-line-strong bg-bg text-ink' : 'border-safe bg-safe-soft text-safe-ink',
      )}
    >
      <p className="flex items-center gap-2 text-lg font-extrabold">
        {cancelado ? <CircleX className="size-6" aria-hidden="true" /> : <CircleCheck className="size-6" aria-hidden="true" />}
        {t(cancelado ? 'claim.cancelledAt' : 'claim.completedAt', { time: chamado.encerrado_em })}
      </p>
      <p className="text-base">{t('claim.needAgain')}</p>
      <BotaoPedirAjuda onClick={onAbrirSOS}>{t('claim.askHelpAgain')}</BotaoPedirAjuda>
    </div>
  )
}

export function ClaimPage({
  chamado,
  carregando = false,
  erro = null,
  onTentarNovamente,
  onCancelar,
  onAbrirSOS,
  pedidoNoAbrigo = null,
  onConfirmarChegada,
  onSairDoAbrigo,
  simulacao = false,
}) {
  const { t } = usePrefs()
  const [confirmando, setConfirmando] = useState(false)
  const [cancelando, setCancelando] = useState(false)
  const [erroCancelar, setErroCancelar] = useState(null)

  if (carregando) return <Carregando texto={t('claim.loading')} />
  if (!chamado && erro) return <ErroApi erro={erro} onTentarNovamente={onTentarNovamente} />
  if (!chamado) return <SemChamado onAbrirSOS={onAbrirSOS} />

  const dados = [
    [t('claim.protocol'), chamado.protocolo],
    [t('claim.description'), chamado.descricao],
    [t('claim.location'), chamado.localizacao],
    [t('claim.openedAt'), chamado.aberto_em],
    ...(chamado.pedidoOrigemId ? [[t('claim.origin'), t('claim.continuation', { id: chamado.pedidoOrigemId })]] : []),
  ]
  // pergunta de chegada: no pedido concluído mostrado; ou, se ele é outro, no pedido em que o morador está no abrigo
  const pedidoChegada = chamado.status === 'concluido' ? chamado : pedidoNoAbrigo

  async function cancelar() {
    setCancelando(true)
    setErroCancelar(null)
    try {
      await onCancelar(chamado.id)
      setConfirmando(false)
    } catch (e) {
      setErroCancelar(e?.message ?? t('claim.cancelError'))
    } finally {
      setCancelando(false)
    }
  }

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-5">
      <div>
        <h1 className="text-3xl font-extrabold">{t('claim.title')}</h1>
        <p className="text-base text-ink2">{t('claim.subtitle')}</p>
      </div>

      {pedidoChegada && onConfirmarChegada && (
        <ChegadaAbrigo chamado={pedidoChegada} onConfirmar={onConfirmarChegada} onSair={onSairDoAbrigo} simulacao={simulacao} />
      )}

      {!chamado.ativo && <Encerrado chamado={chamado} onAbrirSOS={onAbrirSOS} />}

      {chamado.status !== 'cancelado' && (
        <section aria-labelledby="titulo-andamento" className="rounded-2xl border-2 border-line bg-surface p-4 text-ink sm:p-6">
          <h2 id="titulo-andamento" className="mb-5 text-xl font-extrabold">
            {t('claim.progress')}
          </h2>
          <ol>
            {etapasChamado.map((etapa, i) => (
              <Etapa
                key={etapa.id}
                etapa={etapa}
                indice={i}
                atual={chamado.etapaAtual}
                horario={chamado.horarios[i]}
                ultima={i === etapasChamado.length - 1}
              />
            ))}
          </ol>
        </section>
      )}

      <section aria-labelledby="titulo-dados" className="rounded-2xl border-2 border-line bg-surface p-4 text-ink sm:p-6">
        <h2 id="titulo-dados" className="mb-3 text-xl font-extrabold">
          {t('claim.details')}
        </h2>
        <dl className="flex flex-col gap-3">
          {dados.map(([rotulo, valor]) => (
            <div key={rotulo}>
              <dt className="text-sm font-bold uppercase tracking-wide text-ink2">{rotulo}</dt>
              <dd className="text-base font-semibold">{valor}</dd>
            </div>
          ))}
        </dl>
      </section>

      {erroCancelar && (
        <p role="alert" className="rounded-xl border-2 border-crit bg-crit-soft p-3 text-base font-semibold text-crit-ink">
          {erroCancelar}
        </p>
      )}

      {chamado.ativo &&
        (confirmando ? (
          <div
            role="alertdialog"
            aria-label={t('claim.confirmCancelLabel')}
            className="flex flex-col gap-3 rounded-2xl border-2 border-mid bg-mid-soft p-4 text-mid-ink"
          >
            <p className="text-base font-bold">{t('claim.confirmCancel')}</p>
            <div className="flex flex-col gap-2 sm:flex-row">
              <button
                type="button"
                onClick={() => setConfirmando(false)}
                className="min-h-12 flex-1 rounded-xl bg-brand px-4 text-base font-bold text-brand-fg"
              >
                {t('claim.keep')}
              </button>
              <button
                type="button"
                onClick={cancelar}
                disabled={cancelando}
                className="min-h-12 flex-1 rounded-xl border-2 border-mid-ink bg-surface px-4 text-base font-bold text-ink disabled:opacity-60"
              >
                {cancelando ? t('claim.cancelling') : t('claim.yesCancel')}
              </button>
            </div>
          </div>
        ) : (
          <button
            type="button"
            onClick={() => setConfirmando(true)}
            className="min-h-12 self-start rounded-xl px-2 text-base font-bold text-ink2 underline underline-offset-4"
          >
            {t('claim.cancel')}
          </button>
        ))}
    </div>
  )
}
