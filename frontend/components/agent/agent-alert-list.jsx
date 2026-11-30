import { useState } from 'react'
import { CircleCheck, MapPin, Plus } from 'lucide-react'
import { AlertBadge } from '@/components/alert-badge'
import { Carregando, ErroApi } from '@/components/api-state'
import { LinksAreas } from '@/components/area-detail-modal'
import { cn } from '@/lib/utils'
import { tempoAtras } from '@/lib/format'

const ROTULO_STATUS = { ativo: 'Ativo', resolvido: 'Encerrado', cancelado: 'Cancelado' }

function ItemAlerta({ alerta: a, onEncerrar, onVerArea, orgaoId }) {
  const ativo = a.status === 'ativo'
  // a API só deixa o órgão que emitiu encerrar o alerta
  const doMeuOrgao = orgaoId == null || a.orgaoId === orgaoId
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState(null)

  async function encerrar() {
    setEnviando(true)
    setErro(null)
    try {
      await onEncerrar(a)
    } catch (e) {
      setErro(e?.message ?? 'Não foi possível encerrar o alerta.')
    } finally {
      setEnviando(false)
    }
  }
  return (
    <li
      className={cn(
        'flex flex-col gap-3 rounded-2xl border-2 border-line bg-surface p-4 text-ink sm:flex-row sm:items-center sm:justify-between sm:p-5',
        !ativo && 'opacity-80',
      )}
    >
      <div className="flex min-w-0 flex-col gap-1.5">
        <div className="flex flex-wrap items-center gap-2">
          <AlertBadge nivel={a.nivel_severidade} />
          <span className="text-sm font-bold uppercase tracking-wide text-ink2">{ROTULO_STATUS[a.status] ?? a.status}</span>
        </div>
        <p className="text-xl font-extrabold">{a.tipo}</p>
        <p className="flex items-center gap-1.5 text-base text-ink2">
          <MapPin className="size-4 shrink-0" aria-hidden="true" />
          <span>
            <LinksAreas areas={a.areas} textoReserva={a.local} onVerArea={onVerArea} /> ·{' '}
            {a.minutosAtras < 1 ? 'agora mesmo' : tempoAtras(a.minutosAtras)}
          </span>
          {a.fonte && ` · ${a.fonte}`}
        </p>
        <p className="text-base">{a.instrucao}</p>
        {erro && (
          <p role="alert" className="text-sm font-bold text-crit-ink">
            {erro}
          </p>
        )}
      </div>
      {ativo && doMeuOrgao && (
        <button
          type="button"
          onClick={encerrar}
          disabled={enviando}
          aria-label={`Encerrar alerta de ${a.tipo} em ${a.local}`}
          className="flex min-h-12 shrink-0 items-center justify-center gap-2 rounded-xl border-2 border-line-strong px-4 text-base font-bold hover:bg-brand-soft disabled:opacity-60"
        >
          <CircleCheck className="size-5" aria-hidden="true" />
          {enviando ? 'Encerrando…' : 'Encerrar alerta'}
        </button>
      )}
      {ativo && !doMeuOrgao && (
        <p className="shrink-0 text-sm font-semibold text-ink2">Só o órgão que emitiu pode encerrar.</p>
      )}
    </li>
  )
}

export function AgentAlertList({
  alertas,
  carregando = false,
  erro = null,
  onTentarNovamente,
  onNovoAlerta,
  onEncerrar,
  onVerArea,
  cidade = null,
  orgaoId = null,
}) {
  const ordenados = [...alertas].sort((a, b) => {
    if (a.status !== b.status) {
      if (a.status === 'ativo') return -1
      if (b.status === 'ativo') return 1
    }
    return a.minutosAtras - b.minutosAtras
  })

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-3xl font-extrabold">Alertas</h1>
          <p className="text-base text-ink2">
            Alertas emitidos para a população{cidade ? ` de ${cidade.nome}` : ''}. A cidade é a escolhida no Painel.
          </p>
        </div>
        <button
          type="button"
          onClick={onNovoAlerta}
          className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-crit px-5 text-base font-extrabold text-white"
        >
          <Plus className="size-5" aria-hidden="true" />
          Emitir novo alerta
        </button>
      </div>

      {erro && <ErroApi erro={erro} onTentarNovamente={onTentarNovamente} />}
      {carregando && <Carregando texto="Carregando alertas…" />}
      {!carregando && ordenados.length === 0 && !erro && (
        <p className="rounded-xl bg-surface p-4 text-base font-semibold text-ink2">Nenhum alerta emitido ainda.</p>
      )}

      {ordenados.length > 0 && (
        <ul className="flex flex-col gap-3">
          {ordenados.map((a) => (
            <ItemAlerta key={a.id} alerta={a} onEncerrar={onEncerrar} onVerArea={onVerArea} orgaoId={orgaoId} />
          ))}
        </ul>
      )}
    </div>
  )
}
