'use client'

import { useEffect, useRef, useState } from 'react'
import { ArrowLeft, CircleAlert, CircleCheck, DoorOpen, Home, LifeBuoy, ShieldCheck, MapPin, X } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { cn } from '@/lib/utils'
import { usePrefs } from '@/lib/prefs-context'
import { pedidosService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'

/** Lista de abrigos com vaga perto do pedido, para o morador dizer onde chegou. */
function EscolhaAbrigo({ pedidoId, versao, valor, onEscolher }) {
  const { t } = usePrefs()
  const req = useApi((signal) => pedidosService.abrigosSugeridos(pedidoId, { signal }), [pedidoId, versao])
  const abrigos = req.dados ?? []

  // o primeiro da lista (mais perto com vaga) já vem escolhido
  useEffect(() => {
    if (abrigos.length && !abrigos.some((a) => a.id === valor)) onEscolher(abrigos[0].id)
  }, [abrigos, valor, onEscolher])

  if (req.carregando && !req.dados) return <Carregando texto={t('arrive.loadingShelters')} />
  if (req.erro && !req.dados) return <ErroApi erro={req.erro} onTentarNovamente={req.recarregar} />
  if (!abrigos.length) return <p className="rounded-xl border-2 border-line bg-bg p-3 text-base font-semibold">{t('arrive.noShelters')}</p>

  return (
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-2 text-base font-bold">{t('arrive.pickShelter')}</legend>
      {abrigos.map((a) => (
        <label
          key={a.id}
          className={cn(
            'flex min-h-14 cursor-pointer items-start gap-3 rounded-xl border-2 p-3',
            valor === a.id ? 'border-brand bg-brand-soft' : 'border-line-strong',
          )}
        >
          <input
            type="radio"
            name={`abrigo-chegada-${pedidoId}`}
            checked={valor === a.id}
            onChange={() => onEscolher(a.id)}
            className="mt-1 size-5 shrink-0 accent-[var(--sz-brand)]"
          />
          <span className="min-w-0 flex-1">
            <span className="block text-base font-extrabold">{a.nome}</span>
            <span className="flex items-start gap-1 text-sm text-ink2">
              <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              {a.endereco}
            </span>
            <span className="text-sm font-semibold text-ink2">
              {t('arrive.vacancies', { n: a.vagas_disponiveis })} · {t('arrive.km', { km: a.distanciaKm })}
              {a.recomendado && ` · ${t('arrive.recommended')}`}
            </span>
          </span>
        </label>
      ))}
    </fieldset>
  )
}

function Opcao({ Icon, children, onClick, tom }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={cn(
        'flex min-h-14 items-center gap-3 rounded-xl border-2 px-4 text-left text-lg font-extrabold',
        tom === 'help' ? 'border-crit text-crit-ink' : 'border-line-strong text-ink hover:border-brand',
      )}
    >
      <Icon className="size-6 shrink-0" aria-hidden="true" />
      {children}
    </button>
  )
}

/** Mensagem de erro da API ou genérica. */
function Erro({ texto }) {
  if (!texto) return null
  return (
    <p role="alert" className="flex items-start gap-2 rounded-xl border-2 border-crit bg-crit-soft p-3 text-base font-semibold text-crit-ink">
      <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
      {texto}
    </p>
  )
}

/** Depois de responder: o que o morador disse e, se está no abrigo, o botão de saída. */
function Respondido({ chamado, onSair }) {
  const { t } = usePrefs()
  const [confirmando, setConfirmando] = useState(false)
  const [saindo, setSaindo] = useState(false)
  const [erro, setErro] = useState(null)

  const texto =
    chamado.chegada === 'ABRIGO'
      ? chamado.saidaAbrigo_em
        ? t('arrive.leftShelter', { time: chamado.saidaAbrigo_em })
        : t('arrive.doneShelter', { abrigo: chamado.abrigoChegada?.nome ?? '', time: chamado.chegada_em })
      : chamado.chegada === 'LOCAL_SEGURO'
        ? t('arrive.doneSafe', { time: chamado.chegada_em })
        : t('arrive.doneHelp', { time: chamado.chegada_em })

  async function sair() {
    setSaindo(true)
    setErro(null)
    try {
      await onSair(chamado.id)
      setConfirmando(false)
    } catch (e) {
      setErro(e?.message ?? t('arrive.error'))
    } finally {
      setSaindo(false)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <p className="flex items-start gap-2 text-base font-semibold">
        <CircleCheck className="mt-0.5 size-5 shrink-0 text-safe-ink" aria-hidden="true" />
        {texto}
      </p>
      <Erro texto={erro} />
      {chamado.noAbrigo &&
        (confirmando ? (
          <div role="alertdialog" aria-label={t('arrive.leave')} className="flex flex-col gap-2 rounded-xl border-2 border-mid bg-mid-soft p-3 text-mid-ink">
            <p className="text-base font-bold">{t('arrive.leaveConfirm')}</p>
            <div className="flex flex-col gap-2 sm:flex-row">
              <button
                type="button"
                onClick={sair}
                disabled={saindo}
                className="min-h-12 flex-1 rounded-xl bg-brand px-4 text-base font-bold text-brand-fg disabled:opacity-60"
              >
                {saindo ? t('arrive.leaving') : t('arrive.leaveYes')}
              </button>
              <button
                type="button"
                onClick={() => setConfirmando(false)}
                className="min-h-12 flex-1 rounded-xl border-2 border-mid-ink bg-surface px-4 text-base font-bold text-ink"
              >
                {t('arrive.back')}
              </button>
            </div>
          </div>
        ) : (
          <button
            type="button"
            onClick={() => setConfirmando(true)}
            className="flex min-h-12 items-center gap-2 self-start rounded-xl border-2 border-line-strong px-4 text-base font-bold"
          >
            <DoorOpen className="size-5" aria-hidden="true" />
            {t('arrive.leave')}
          </button>
        ))}
    </div>
  )
}

/**
 * Pergunta, depois que o agente conclui o pedido: "você chegou a um local seguro?".
 * Sem resposta: as três opções. Respondido: o resumo (e "Saí do abrigo", se for o caso).
 * onConfirmar(id, { situacao, abrigoId, mensagem }) e onSair(id) gravam na API.
 */
export function ChegadaAbrigo({ chamado, onConfirmar, onSair, simulacao = false, className }) {
  const { t } = usePrefs()
  const [passo, setPasso] = useState('escolha') // escolha | abrigo | ajuda
  const [abrigoId, setAbrigoId] = useState(null)
  const [mensagem, setMensagem] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState(null)
  // recarrega a lista quando o abrigo escolhido lotou
  const [versaoLista, setVersaoLista] = useState(0)

  async function enviar(situacao) {
    if (enviando) return
    setEnviando(true)
    setErro(null)
    try {
      await onConfirmar(chamado.id, { situacao, abrigoId: situacao === 'ABRIGO' ? abrigoId : null, mensagem })
    } catch (e) {
      setErro(e?.message ?? t('arrive.error'))
      if (situacao === 'ABRIGO' && e?.status === 422) setVersaoLista((v) => v + 1)
    } finally {
      setEnviando(false)
    }
  }

  return (
    <section
      aria-labelledby={`chegada-titulo-${chamado.id}`}
      className={cn('flex flex-col gap-3 rounded-2xl border-2 border-info bg-surface p-4 text-ink sm:p-5', className)}
    >
      <h2 id={`chegada-titulo-${chamado.id}`} className="flex items-center gap-2 text-xl font-extrabold">
        <Home className="size-6 shrink-0 text-info" aria-hidden="true" />
        {t('arrive.title')}
      </h2>

      {chamado.chegada ? (
        <Respondido chamado={chamado} onSair={onSair} />
      ) : (
        <>
          {passo === 'escolha' && (
            <>
              <p className="text-base text-ink2">{t('arrive.desc', { protocolo: chamado.protocolo })}</p>
              <div className="flex flex-col gap-2">
                <Opcao Icon={Home} onClick={() => setPasso('abrigo')}>
                  {t('arrive.optShelter')}
                </Opcao>
                <Opcao Icon={ShieldCheck} onClick={() => enviar('LOCAL_SEGURO')}>
                  {t('arrive.optSafe')}
                </Opcao>
                <Opcao Icon={LifeBuoy} tom="help" onClick={() => setPasso('ajuda')}>
                  {t('arrive.optHelp')}
                </Opcao>
              </div>
            </>
          )}

          {passo === 'abrigo' && (
            <>
              <EscolhaAbrigo pedidoId={chamado.id} versao={versaoLista} valor={abrigoId} onEscolher={setAbrigoId} />
              {simulacao && <p className="text-sm font-semibold text-ink2">{t('arrive.simNote')}</p>}
              <button
                type="button"
                onClick={() => enviar('ABRIGO')}
                disabled={!abrigoId || enviando}
                className="min-h-14 rounded-xl bg-safe px-6 text-lg font-extrabold text-white disabled:opacity-60"
              >
                {enviando ? t('arrive.sending') : t('arrive.confirmShelter')}
              </button>
            </>
          )}

          {passo === 'ajuda' && (
            <>
              <label htmlFor={`chegada-msg-${chamado.id}`} className="text-base font-bold">
                {t('arrive.helpLabel')}
              </label>
              <textarea
                id={`chegada-msg-${chamado.id}`}
                value={mensagem}
                onChange={(e) => setMensagem(e.target.value)}
                maxLength={300}
                rows={3}
                placeholder={t('arrive.helpPlaceholder')}
                className="w-full resize-none rounded-xl border-2 border-line-strong bg-surface p-3 text-lg text-ink placeholder:text-ink2"
              />
              <button
                type="button"
                onClick={() => enviar('PRECISA_AJUDA')}
                disabled={enviando}
                className="min-h-14 rounded-xl bg-[#DC2626] px-6 text-lg font-extrabold text-white disabled:opacity-60"
              >
                {enviando ? t('arrive.sending') : t('arrive.sendHelp')}
              </button>
            </>
          )}

          <Erro texto={erro} />
          {enviando && passo === 'escolha' && (
            <p role="status" className="text-base font-bold text-ink2">
              {t('arrive.sending')}
            </p>
          )}

          {passo !== 'escolha' && (
            <button
              type="button"
              onClick={() => {
                setPasso('escolha')
                setErro(null)
              }}
              className="flex min-h-11 items-center gap-1.5 self-start text-base font-bold text-ink2 underline underline-offset-4"
            >
              <ArrowLeft className="size-4" aria-hidden="true" />
              {t('arrive.back')}
            </button>
          )}
        </>
      )}
    </section>
  )
}

/** A mesma pergunta em tela cheia, assim que o pedido é concluído. */
export function ChegadaAbrigoModal({ chamado, onConfirmar, onSair, onFechar, simulacao }) {
  const { t } = usePrefs()
  const fechar = useRef(null)

  useEffect(() => {
    fechar.current?.focus()
    const aoTeclar = (e) => e.key === 'Escape' && onFechar()
    document.addEventListener('keydown', aoTeclar)
    return () => document.removeEventListener('keydown', aoTeclar)
  }, [onFechar])

  return (
    <div className="fixed inset-0 z-[118] flex items-end justify-center bg-black/70 sm:items-center sm:p-4">
      <div role="dialog" aria-modal="true" aria-label={t('arrive.title')} className="max-h-full w-full max-w-md overflow-y-auto rounded-t-3xl bg-surface p-2 shadow-2xl sm:rounded-3xl">
        <div className="flex justify-end">
          <button
            ref={fechar}
            type="button"
            onClick={onFechar}
            aria-label={chamado.chegada ? t('arrive.close') : t('arrive.later')}
            className="flex size-11 items-center justify-center rounded-full hover:bg-brand-soft"
          >
            <X className="size-6" aria-hidden="true" />
          </button>
        </div>
        <ChegadaAbrigo chamado={chamado} onConfirmar={onConfirmar} onSair={onSair} simulacao={simulacao} className="border-0 pt-0" />
        <div className="px-4 pb-3">
          <button
            type="button"
            onClick={onFechar}
            className="min-h-12 w-full rounded-xl border-2 border-line-strong px-4 text-base font-bold text-ink"
          >
            {chamado.chegada ? t('arrive.close') : t('arrive.later')}
          </button>
        </div>
      </div>
    </div>
  )
}
