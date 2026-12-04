'use client'

import { useState } from 'react'
import { ArrowRight, CircleCheck, CircleHelp, CircleX, Clock, DoorOpen, HandHelping, Home, Inbox, ShieldCheck, LifeBuoy, MapPin, Phone, Truck } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { SelectField } from '@/components/agent/fields'
import { cn } from '@/lib/utils'
import { statusPedido } from '@/lib/agent-data'

const estilosStatus = {
  recebido: { Icon: HandHelping, badge: 'bg-help-soft text-help-ink border-help' },
  atendimento: { Icon: Truck, badge: 'bg-info-soft text-info-ink border-info' },
  concluido: { Icon: CircleCheck, badge: 'bg-safe-soft text-safe-ink border-safe' },
  cancelado: { Icon: CircleX, badge: 'bg-bg text-ink2 border-line-strong' },
}

const ordemStatus = { recebido: 0, atendimento: 1, concluido: 2, cancelado: 3 }

export const FILTROS_STATUS_PEDIDO = [
  { value: 'ativos', label: 'Em aberto (recebidos e em atendimento)' },
  { value: 'recebido', label: 'Recebidos' },
  { value: 'atendimento', label: 'Em atendimento' },
  { value: 'concluido', label: 'Concluídos (acompanhar chegada ao abrigo)' },
  { value: 'cancelado', label: 'Cancelados' },
]

const telefoneFormatado = (t = '') =>
  t.length === 11 ? `(${t.slice(0, 2)}) ${t.slice(2, 7)}-${t.slice(7)}` : t.length === 10 ? `(${t.slice(0, 2)}) ${t.slice(2, 6)}-${t.slice(6)}` : t

function StatusBadge({ status }) {
  const { Icon, badge } = estilosStatus[status]
  const label = statusPedido.find((s) => s.id === status).label
  return (
    <span
      className={cn(
        'inline-flex min-h-7 items-center gap-1.5 rounded-md border-l-4 px-2.5 py-1 text-xs font-extrabold uppercase tracking-wider',
        badge,
      )}
    >
      <Icon className="size-4 shrink-0" aria-hidden="true" />
      {label}
    </span>
  )
}

function Filtros({ filtros, onFiltros, areas, cidade }) {
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <SelectField
        id="pedidos-status"
        label="Situação"
        value={filtros.status}
        onChange={(e) => onFiltros({ ...filtros, status: e.target.value })}
        options={FILTROS_STATUS_PEDIDO}
      />
      <SelectField
        id="pedidos-area"
        label={cidade ? `Área de risco em ${cidade.nome}` : 'Área de risco'}
        value={filtros.areaId}
        onChange={(e) => onFiltros({ ...filtros, areaId: e.target.value })}
        options={[{ value: '', label: 'Todas as áreas da cidade' }, ...areas.map((a) => ({ value: String(a.id), label: a.nome }))]}
      />
    </div>
  )
}

/** O que o morador respondeu depois da conclusão (ou que ainda não respondeu). */
function PosAtendimento({ p, onRegistrarSaida }) {
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState(null)
  if (p.status !== 'concluido') return null

  async function registrarSaida() {
    setEnviando(true)
    setErro(null)
    try {
      await onRegistrarSaida(p)
    } catch (e) {
      setErro(e?.message ?? 'Não foi possível registrar a saída.')
    } finally {
      setEnviando(false)
    }
  }

  const info = {
    ABRIGO: {
      Icon: Home,
      classe: 'border-safe bg-safe-soft text-safe-ink',
      texto: p.saidaAbrigo_em
        ? `Esteve no abrigo ${p.abrigoChegada?.nome ?? ''} (chegou às ${p.chegada_em}, saiu às ${p.saidaAbrigo_em})`
        : `No abrigo ${p.abrigoChegada?.nome ?? ''} desde ${p.chegada_em}`,
    },
    LOCAL_SEGURO: { Icon: ShieldCheck, classe: 'border-safe bg-safe-soft text-safe-ink', texto: `Em local seguro (confirmou às ${p.chegada_em})` },
    PRECISA_AJUDA: { Icon: LifeBuoy, classe: 'border-help bg-help-soft text-help-ink', texto: `Ainda precisa de ajuda: novo pedido aberto às ${p.chegada_em}` },
  }[p.chegada] ?? { Icon: CircleHelp, classe: 'border-mid bg-mid-soft text-mid-ink', texto: 'Ainda não respondeu onde está. Vale fazer contato.' }

  return (
    <div className="flex flex-col gap-2">
      <p className={cn('flex items-start gap-2 rounded-lg border-l-4 px-3 py-2 text-sm font-bold', info.classe)}>
        <info.Icon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        {info.texto}
      </p>
      {p.noAbrigo && onRegistrarSaida && (
        <button
          type="button"
          onClick={registrarSaida}
          disabled={enviando}
          className="flex min-h-11 items-center gap-2 self-start rounded-xl border-2 border-line-strong px-3 text-sm font-bold disabled:opacity-60"
        >
          <DoorOpen className="size-4" aria-hidden="true" />
          {enviando ? 'Liberando a vaga…' : 'Registrar saída do abrigo'}
        </button>
      )}
      {erro && (
        <p role="alert" className="text-sm font-bold text-crit-ink">
          {erro}
        </p>
      )}
    </div>
  )
}

/** Resumo do acompanhamento dos pedidos concluídos da lista. */
function ResumoChegada({ pedidos }) {
  const concluidos = pedidos.filter((p) => p.status === 'concluido')
  if (!concluidos.length) return null
  const contar = (f) => concluidos.filter(f).length
  const itens = [
    ['No abrigo', contar((p) => p.noAbrigo)],
    ['Em local seguro', contar((p) => p.chegada === 'LOCAL_SEGURO')],
    ['Pediram ajuda de novo', contar((p) => p.chegada === 'PRECISA_AJUDA')],
    ['Sem resposta', contar((p) => !p.chegada)],
  ]
  return (
    <dl aria-label="Acompanhamento depois do atendimento" className="grid grid-cols-2 gap-2 sm:grid-cols-4">
      {itens.map(([rotulo, n]) => (
        <div key={rotulo} className="rounded-xl border-2 border-line bg-surface p-3">
          <dt className="text-sm font-bold text-ink2">{rotulo}</dt>
          <dd className="text-2xl font-extrabold">{n}</dd>
        </div>
      ))}
    </dl>
  )
}

function PedidoItem({ p, onAvancar, onRegistrarSaida }) {
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState(null)
  const proxima = statusPedido.find((s) => s.id === p.status).proxima
  const novo = p.status === 'recebido'

  async function avancar() {
    setEnviando(true)
    setErro(null)
    try {
      await onAvancar(p)
    } catch (e) {
      setErro(e?.message ?? 'Não foi possível atualizar o pedido.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <li
      className={cn(
        'flex flex-col gap-4 rounded-2xl border-2 p-4 text-ink sm:flex-row sm:items-center sm:justify-between sm:p-5',
        novo ? 'border-help bg-help-soft' : 'border-line bg-surface',
      )}
    >
      <div className="flex min-w-0 flex-col gap-1.5">
        <div className="flex flex-wrap items-center gap-2">
          <p className="text-xl font-extrabold">{p.protocolo}</p>
          <StatusBadge status={p.status} />
        </div>
        <p className="text-lg font-bold">{p.solicitante}</p>
        {p.pedidoOrigemId && <p className="text-sm font-bold text-help-ink">Continuação do pedido #{p.pedidoOrigemId}</p>}
        <p className="text-base">{p.descricao}</p>
        <p className="flex items-start gap-1.5 text-base text-ink2">
          <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          {p.localizacao}
        </p>
        {p.telefone && (
          <a
            href={`tel:${p.telefone}`}
            className="flex min-h-11 items-center gap-1.5 self-start text-base font-bold text-ink underline underline-offset-4"
          >
            <Phone className="size-4 shrink-0" aria-hidden="true" />
            {telefoneFormatado(p.telefone)}
          </a>
        )}
        <p className="flex items-center gap-1.5 text-sm font-semibold text-ink2">
          <Clock className="size-4 shrink-0" aria-hidden="true" />
          Aberto às {p.horario}
          {p.encerrado_em && ` · ${p.status === 'cancelado' ? 'cancelado' : 'concluído'} às ${p.encerrado_em}`}
        </p>
        <PosAtendimento p={p} onRegistrarSaida={onRegistrarSaida} />
        {erro && (
          <p role="alert" className="text-sm font-bold text-crit-ink">
            {erro}
          </p>
        )}
      </div>

      {proxima ? (
        <button
          type="button"
          onClick={avancar}
          disabled={enviando}
          aria-label={`${proxima} — pedido ${p.protocolo}`}
          className="flex min-h-12 shrink-0 items-center justify-center gap-2 rounded-xl bg-brand px-5 text-base font-extrabold text-brand-fg disabled:opacity-60"
        >
          {enviando ? 'Salvando…' : proxima}
          <ArrowRight className="size-5" aria-hidden="true" />
        </button>
      ) : (
        <p className="flex min-h-12 shrink-0 items-center gap-2 text-base font-bold text-ink2">
          {p.status === 'cancelado' ? (
            <CircleX className="size-5" aria-hidden="true" />
          ) : (
            <CircleCheck className="size-5 text-safe-ink" aria-hidden="true" />
          )}
          {p.status === 'cancelado' ? 'Cancelado pelo morador' : 'Atendimento finalizado'}
        </p>
      )}
    </li>
  )
}

/** Fila de pedidos de ajuda (SOS) da cidade do agente, com filtros de situação e área. */
export function HelpRequestQueue({
  pedidos,
  carregando,
  erro,
  onTentarNovamente,
  filtros,
  onFiltros,
  areas,
  cidade,
  onAvancar,
  onRegistrarSaida,
}) {
  const ordenados = [...pedidos].sort((a, b) => {
    if (ordemStatus[a.status] !== ordemStatus[b.status]) return ordemStatus[a.status] - ordemStatus[b.status]
    return b.minutosAtras - a.minutosAtras // mais antigo primeiro: quem espera há mais tempo
  })

  return (
    <section aria-labelledby="fila-titulo" className="flex flex-col gap-3">
      <div className="flex items-baseline justify-between gap-3">
        <h2 id="fila-titulo" className="text-2xl font-extrabold">
          Pedidos de ajuda{cidade ? ` em ${cidade.nome}` : ''}
        </h2>
        <p className="text-sm font-semibold text-ink2" aria-live="polite">
          {carregando ? 'Buscando…' : `${pedidos.length} ${pedidos.length === 1 ? 'pedido' : 'pedidos'}`}
        </p>
      </div>

      <Filtros filtros={filtros} onFiltros={onFiltros} areas={areas} cidade={cidade} />

      <ResumoChegada pedidos={pedidos} />

      {erro && <ErroApi erro={erro} onTentarNovamente={onTentarNovamente} />}
      {carregando && pedidos.length === 0 && <Carregando texto="Buscando pedidos de ajuda…" />}

      {!carregando && !erro && pedidos.length === 0 && (
        <p className="flex items-center gap-3 rounded-2xl border-2 border-dashed border-line-strong bg-surface p-6 text-base font-semibold text-ink2">
          <Inbox className="size-6 shrink-0" aria-hidden="true" />
          Nenhum pedido com esses filtros.
        </p>
      )}

      <ul className="flex flex-col gap-3">
        {ordenados.map((p) => (
          <PedidoItem key={p.id} p={p} onAvancar={onAvancar} onRegistrarSaida={onRegistrarSaida} />
        ))}
      </ul>
    </section>
  )
}
