'use client'

import { useState } from 'react'
import { CircleAlert, FlaskConical, LogIn, LogOut, MapPin } from 'lucide-react'
import { usePrefs } from '@/lib/prefs-context'
import { cn } from '@/lib/utils'

/**
 * Caixa da simulação do simpósio: na Visão geral do morador (abaixo de "Alertas
 * recentes") e no painel do agente (perfil="agente").
 * Só aparece com a simulação ativa na API. Fora do modo convida a entrar; dentro,
 * mostra onde o participante "está" (ou, para o agente, que ele alerta a área da
 * simulação) e permite sair.
 */
export function SimulacaoCaixa({ simulacao, emSimulacao, onEntrar, onSair, perfil = 'morador', className }) {
  const { t } = usePrefs()
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState(null)

  if (!simulacao?.ativa) return null
  const agente = perfil === 'agente'

  async function alternar() {
    setEnviando(true)
    setErro(null)
    try {
      await (emSimulacao ? onSair() : onEntrar())
    } catch (e) {
      setErro(e?.message ?? t('sim.error'))
    } finally {
      setEnviando(false)
    }
  }

  return (
    <section
      aria-labelledby="simulacao-titulo"
      className={cn(
        'flex w-full flex-col gap-3 rounded-2xl border-2 p-4 text-ink',
        emSimulacao ? 'border-mid bg-mid-soft' : 'border-line-strong bg-surface',
        className,
      )}
    >
      <div className="flex items-start gap-3">
        <FlaskConical className={cn('mt-0.5 size-6 shrink-0', emSimulacao ? 'text-mid-ink' : 'text-info')} aria-hidden="true" />
        <div className="min-w-0">
          <h2 id="simulacao-titulo" className="text-lg font-extrabold">
            {emSimulacao ? t('sim.inTitle') : t('sim.title')}
          </h2>
          {emSimulacao ? (
            <p className="flex items-start gap-1.5 text-base">
              <MapPin className="mt-1 size-4 shrink-0" aria-hidden="true" />
              {t(agente ? 'sim.agentInDesc' : 'sim.inDesc', { local: simulacao.local })}
            </p>
          ) : (
            <p className="text-base text-ink2">{t(agente ? 'sim.agentDesc' : 'sim.desc', { local: simulacao.local })}</p>
          )}
        </div>
      </div>

      {erro && (
        <p role="alert" className="flex items-start gap-2 text-sm font-semibold text-crit-ink">
          <CircleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          {erro}
        </p>
      )}

      <button
        type="button"
        onClick={alternar}
        disabled={enviando}
        className={cn(
          'flex min-h-12 items-center justify-center gap-2 rounded-xl px-4 text-base font-extrabold disabled:opacity-60',
          emSimulacao ? 'border-2 border-mid-ink bg-surface text-ink' : 'bg-brand text-brand-fg',
        )}
      >
        {emSimulacao ? <LogOut className="size-5" aria-hidden="true" /> : <LogIn className="size-5" aria-hidden="true" />}
        {enviando ? t('sim.wait') : emSimulacao ? t('sim.leave') : t('sim.enter')}
      </button>
    </section>
  )
}
