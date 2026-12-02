'use client'

import { useEffect, useRef } from 'react'
import { Check, FlaskConical, MapPin, Route, ShieldCheck } from 'lucide-react'
import { MapsRedirectButton } from '@/components/maps-redirect-button'
import { distanciaAbrigo } from '@/lib/format'
import { usePrefs } from '@/lib/prefs-context'
import { severidades } from '@/lib/severity'
import { cn } from '@/lib/utils'

/**
 * Visual da tela cheia por categoria. Crítico e alto: vermelho; médio: laranja;
 * baixo: azul claro. Classes completas para o Tailwind detectar em build.
 */
const TEMAS = {
  urgente: {
    fundo: 'bg-gradient-to-b from-[#7F1D1D] via-[#991B1B] to-[#450A0A] text-white',
    etiqueta: 'bg-white text-[#991B1B]',
    icone: 'bg-white/15 ring-white/40',
    caixa: 'bg-black/25',
    secundario: 'text-white/90',
    contorno: 'border-white text-white',
    rota: 'text-[#7F1D1D]',
  },
  atencao: {
    fundo: 'bg-gradient-to-b from-[#9A3412] via-[#C2410C] to-[#7C2D12] text-white',
    etiqueta: 'bg-white text-[#9A3412]',
    icone: 'bg-white/15 ring-white/40',
    caixa: 'bg-black/20',
    secundario: 'text-white/90',
    contorno: 'border-white text-white',
    rota: 'text-[#7C2D12]',
  },
  aviso: {
    fundo: 'bg-gradient-to-b from-[#EFF6FF] via-[#DBEAFE] to-[#BFDBFE] text-[#0C2A4D]',
    etiqueta: 'bg-[#1E3A8A] text-white',
    icone: 'bg-white/70 ring-[#1E3A8A]/30',
    caixa: 'bg-white/70',
    secundario: 'text-[#1E3A5F]',
    contorno: 'border-[#1E3A8A] text-[#1E3A8A]',
    rota: 'text-[#1E3A8A]',
  },
}

const TEMA_DO_NIVEL = { critico: 'urgente', alto: 'urgente', medio: 'atencao', info: 'aviso' }

// Vibração ao abrir (Android; o iPhone ignora). Mais forte quanto mais grave.
const VIBRACAO = { critico: [400, 150, 400, 150, 400], alto: [400, 150, 400], medio: [250, 150, 250] }

/**
 * Tela cheia de um alerta ativo para o morador: aparece uma vez por alerta,
 * com cor, recomendações e botões de acordo com a categoria.
 * Na simulação do simpósio, mostra a etiqueta de exercício.
 */
export function AlertTakeover({ alerta, abrigo, simulacao = false, onRota, onSeguro, onFechar }) {
  const { t } = usePrefs()
  const nivel = alerta.nivel_severidade in TEMA_DO_NIVEL ? alerta.nivel_severidade : 'info'
  const tema = TEMAS[TEMA_DO_NIVEL[nivel]]
  const { Icon } = severidades[nivel]
  // baixo é só um aviso: sem rota de evacuação nem "estou seguro"
  const informativo = nivel === 'info'
  const recomendacoes = [1, 2, 3].map((n) => t(`take.rec.${nivel}.${n}`))

  const botaoPrincipal = useRef(null)
  const botaoSeguro = useRef(null)
  const botaoEntendi = useRef(null)
  // sempre a versão mais recente de onFechar, sem reconfigurar o efeito abaixo
  const fecharRef = useRef(onFechar)
  useEffect(() => {
    fecharRef.current = onFechar
  }, [onFechar])

  // Configura ao abrir cada alerta: se rodasse a cada render, roubaria o foco de volta
  // toda vez que o painel atualizasse (alertas, localização, abrigos).
  useEffect(() => {
    // sem abrigo não há botão de rota: o foco vai para "Estou seguro" (ou "Entendi")
    ;(botaoPrincipal.current ?? botaoSeguro.current ?? botaoEntendi.current)?.focus()
    const padrao = VIBRACAO[nivel]
    if (padrao && typeof navigator !== 'undefined' && 'vibrate' in navigator) navigator.vibrate(padrao)
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const aoTeclar = (e) => e.key === 'Escape' && fecharRef.current()
    document.addEventListener('keydown', aoTeclar)
    return () => {
      document.body.style.overflow = overflow
      document.removeEventListener('keydown', aoTeclar)
    }
  }, [alerta.id, nivel])

  return (
    <div
      role="alertdialog"
      aria-modal="true"
      aria-labelledby="takeover-titulo"
      aria-describedby="takeover-instrucao"
      className={cn('fixed inset-0 z-[100] overflow-y-auto', tema.fundo)}
    >
      <div className="mx-auto flex min-h-full max-w-2xl flex-col items-center justify-center gap-6 px-5 pb-32 pt-12 text-center">
        {simulacao && (
          <p className="flex items-center gap-2 rounded-full border-2 border-dashed border-current px-4 py-1.5 text-sm font-extrabold tracking-wider">
            <FlaskConical className="size-4" aria-hidden="true" />
            {t('take.sim')}
          </p>
        )}

        <span className={cn('flex size-28 items-center justify-center rounded-full ring-4', tema.icone)}>
          <Icon className="size-16" aria-hidden="true" />
        </span>

        <p className={cn('rounded-full px-4 py-1.5 text-base font-extrabold tracking-widest', tema.etiqueta)}>
          {t(`take.tag.${nivel}`)}
        </p>

        <div className="flex flex-col gap-3">
          <h1 id="takeover-titulo" className="text-balance text-4xl font-extrabold leading-tight sm:text-5xl">
            {alerta.tipo}
          </h1>
          <p className={cn('flex items-center justify-center gap-2 text-xl font-semibold', tema.secundario)}>
            <MapPin className="size-6" aria-hidden="true" />
            {alerta.local}
          </p>
        </div>

        <p id="takeover-instrucao" className="text-balance text-2xl font-bold leading-snug">
          {alerta.instrucao}
        </p>

        <section aria-labelledby="takeover-rec" className={cn('w-full rounded-2xl px-5 py-4 text-left', tema.caixa)}>
          <h2 id="takeover-rec" className="text-lg font-extrabold">
            {t('take.recTitle')}
          </h2>
          <ul className="mt-2 flex flex-col gap-2">
            {recomendacoes.map((texto) => (
              <li key={texto} className="flex items-start gap-2.5 text-lg font-semibold leading-snug">
                <Check className="mt-1 size-5 shrink-0" aria-hidden="true" />
                {texto}
              </li>
            ))}
          </ul>
        </section>

        {abrigo && !informativo && (
          <p className={cn('rounded-xl px-4 py-3 text-lg font-semibold', tema.caixa)}>
            {abrigo.nome} · {distanciaAbrigo(abrigo)}
          </p>
        )}

        <div className="flex w-full flex-col gap-3">
          {abrigo && !informativo && (
            <MapsRedirectButton
              anchorRef={botaoPrincipal}
              variante="claro"
              className={tema.rota}
              Icon={Route}
              coords={abrigo.coords}
              endereco={abrigo.endereco}
              destinoNome={abrigo.nome}
              onClick={onRota}
            >
              {t('take.route')}
            </MapsRedirectButton>
          )}
          {informativo ? (
            <button
              ref={botaoEntendi}
              type="button"
              onClick={onFechar}
              className="flex min-h-16 items-center justify-center gap-3 rounded-2xl bg-[#1E3A8A] px-6 text-xl font-extrabold text-white"
            >
              <Check className="size-6" aria-hidden="true" />
              {t('take.ok')}
            </button>
          ) : (
            <button
              ref={botaoSeguro}
              type="button"
              onClick={onSeguro}
              className={cn('flex min-h-16 items-center justify-center gap-3 rounded-2xl border-4 px-6 text-xl font-extrabold', tema.contorno)}
            >
              <ShieldCheck className="size-6" aria-hidden="true" />
              {t('take.safe')}
            </button>
          )}
          {!informativo && (
            <button type="button" onClick={onFechar} className="min-h-12 text-base font-bold underline underline-offset-4">
              {t('take.dismiss')}
            </button>
          )}
        </div>
      </div>
    </div>
  )
}
