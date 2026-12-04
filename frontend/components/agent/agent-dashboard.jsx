import { Building2, HandHelping, Home, Plus, TriangleAlert } from 'lucide-react'
import { SelectField } from '@/components/agent/fields'
import { HelpRequestQueue } from '@/components/agent/help-request-queue'
import { SafeReports } from '@/components/agent/safe-reports'
import { MetricCard } from '@/components/metric-card'
import { useAuth } from '@/lib/auth-context'

function legendaAlertas(alertas, carregando) {
  if (carregando) return 'Buscando alertas'
  const ultimas24h = alertas.filter((a) => a.status !== 'cancelado' && a.minutosAtras < 24 * 60).length
  return ultimas24h > 0 ? `+${ultimas24h} nas últimas 24 h` : 'Nenhum novo nas últimas 24 h'
}

export function AgentDashboard({
  alertas,
  carregandoAlertas = false,
  pedidosReq,
  emAberto,
  filtrosPedidos,
  onFiltrosPedidos,
  areasDaCidade,
  avisosReq,
  abrigos,
  cidadeAgente,
  onTrocarCidade,
  onAvancarPedido,
  onRegistrarSaida,
  onNovoAlerta,
  onVerAlertas,
  onVerAbrigos,
  caixaSimulacao, // caixa "Entrar na simulação" (só aparece com a simulação ativa)
}) {
  const { usuario } = useAuth()
  const ativos = alertas.filter((a) => a.status === 'ativo').length
  const { cidade, cidades } = cidadeAgente
  const pendentes = emAberto.filter((p) => p.status === 'recebido').length
  const emAtendimento = emAberto.filter((p) => p.status === 'atendimento').length
  const comVagas = abrigos.filter((a) => a.vagas_disponiveis > 0)
  const totalVagas = comVagas.reduce((soma, a) => soma + a.vagas_disponiveis, 0)

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="flex items-center gap-2 text-sm font-bold uppercase tracking-wide text-ink2">
            <Building2 className="size-4" aria-hidden="true" />
            {usuario.orgaoNome}
          </p>
          <h1 className="text-3xl font-extrabold">Painel do agente</h1>
          <p className="text-base text-ink2">Acompanhe alertas, pedidos de ajuda e abrigos da sua região.</p>
          {cidades.length > 0 && (
            <SelectField
              id="painel-regiao"
              label="Região"
              value={cidade?.codigoIbge ?? ''}
              onChange={(e) => onTrocarCidade(e.target.value)}
              options={cidades.map((c) => ({ value: c.codigoIbge, label: `${c.nome} (${c.uf})` }))}
              className="mt-3 sm:w-72"
            />
          )}
        </div>
        <button
          type="button"
          onClick={onNovoAlerta}
          className="flex min-h-14 items-center justify-center gap-2 rounded-xl bg-crit px-6 text-lg font-extrabold text-white"
        >
          <Plus className="size-6" aria-hidden="true" />
          Emitir novo alerta
        </button>
      </div>

      {caixaSimulacao}

      <div className="grid gap-3 md:grid-cols-3">
        <MetricCard
          rotulo="Alertas ativos"
          valor={carregandoAlertas ? '…' : ativos}
          legenda={legendaAlertas(alertas, carregandoAlertas)}
          Icon={TriangleAlert}
          tom="critico"
          onClick={onVerAlertas}
          acao="Ver alertas"
        />
        <MetricCard
          rotulo="Pedidos de ajuda pendentes"
          valor={pendentes}
          legenda={
            pendentes > 0
              ? `Aguardando atendimento${emAtendimento ? ` · ${emAtendimento} em atendimento` : ''}`
              : emAtendimento
                ? `${emAtendimento} em atendimento`
                : 'Nenhum pedido na fila'
          }
          Icon={HandHelping}
          tom="ajuda"
          destaque={pendentes > 0}
        />
        <MetricCard
          rotulo="Abrigos com vagas"
          valor={comVagas.length}
          legenda={`${totalVagas} vagas disponíveis${cidade ? ` em ${cidade.nome}` : ''}`}
          Icon={Home}
          tom="seguro"
          onClick={onVerAbrigos}
          acao="Ver abrigos"
        />
      </div>

      <HelpRequestQueue
        pedidos={pedidosReq.dados ?? []}
        carregando={pedidosReq.carregando && !pedidosReq.dados}
        erro={pedidosReq.erro}
        onTentarNovamente={pedidosReq.recarregar}
        filtros={filtrosPedidos}
        onFiltros={onFiltrosPedidos}
        areas={areasDaCidade}
        cidade={cidade}
        onAvancar={onAvancarPedido}
        onRegistrarSaida={onRegistrarSaida}
      />

      <SafeReports
        avisos={avisosReq.dados ?? []}
        carregando={avisosReq.carregando && !avisosReq.dados}
        erro={avisosReq.erro}
        onTentarNovamente={avisosReq.recarregar}
        cidade={cidade}
      />
    </div>
  )
}
