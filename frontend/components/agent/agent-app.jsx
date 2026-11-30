'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import { AgentAlertList } from '@/components/agent/agent-alert-list'
import { AgentDashboard } from '@/components/agent/agent-dashboard'
import { AgentNavbar } from '@/components/agent/agent-navbar'
import { HistoryList } from '@/components/agent/history-list'
import { NewAlertModal } from '@/components/agent/new-alert-modal'
import { ShelterList } from '@/components/agent/shelter-list'
import { ForecastPage } from '@/components/forecast-page'
import { abrigosService, alertasService, areasRiscoService, avisosSeguroService, pedidosService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { useAuth } from '@/lib/auth-context'
import { TeamPage } from '@/components/agent/team-page'
import { useCidadeDoAgente } from '@/lib/use-cidade-agente'
import { useDetalheArea } from '@/lib/use-detalhe-area'
import { tiposEvento } from '@/lib/agent-data'

const INTERVALO_ATUALIZACAO_MS = 60 * 1000
// pedidos de ajuda chegam a qualquer momento: a fila atualiza mais rápido
const INTERVALO_PEDIDOS_MS = 20 * 1000
const FILTROS_PEDIDOS_INICIAIS = { status: 'ativos', areaId: '' }

// a cidade (região) do agente filtra alertas: os simulados nesta tela entram sempre
const alertaDaCidade = (a, ibge) => a.simulado || !ibge || a.areas.some((ar) => ar.codigoIbge === ibge)

export function AgentApp({ onLogout }) {
  const { usuario } = useAuth()
  const { verArea, modalArea } = useDetalheArea()
  const [view, setView] = useState('painel')
  const [modalAlerta, setModalAlerta] = useState(null)
  const [aviso, setAviso] = useState('')

  const alertasReq = useApi((signal) => alertasService.listar({}, { signal }), [])

  // cidade (região) em que o agente trabalha: filtra pedidos, alertas, histórico, abrigos e previsão.
  // Sem escolha salva, é a cidade do órgão dele.
  const cidadeAgente = useCidadeDoAgente(true, usuario?.orgaoCodigoIbge)
  const ibgeAgente = cidadeAgente.cidade?.codigoIbge
  const nomeCidadeAgente = cidadeAgente.cidade?.nome

  // pedidos de ajuda da cidade: a fila (com filtros) e o total em aberto para o card do painel
  const [filtrosPedidos, setFiltrosPedidos] = useState(FILTROS_PEDIDOS_INICIAIS)
  const trocarCidade = (codigo) => {
    cidadeAgente.escolher(codigo)
    setFiltrosPedidos((f) => ({ ...f, areaId: '' })) // a área é da cidade anterior
  }
  const pedidosReq = useApi(
    (signal) =>
      ibgeAgente
        ? pedidosService.fila({ status: filtrosPedidos.status, ibge: ibgeAgente, areaId: filtrosPedidos.areaId || undefined }, { signal })
        : Promise.resolve([]),
    [ibgeAgente, filtrosPedidos.status, filtrosPedidos.areaId],
  )
  const emAbertoReq = useApi(
    (signal) => (ibgeAgente ? pedidosService.fila({ status: 'ativos', ibge: ibgeAgente }, { signal }) : Promise.resolve([])),
    [ibgeAgente],
  )
  // moradores da cidade que avisaram "estou seguro" nas últimas 24 h
  const avisosReq = useApi(
    (signal) => (ibgeAgente ? avisosSeguroService.daCidade({ ibge: ibgeAgente }, { signal }) : Promise.resolve([])),
    [ibgeAgente],
  )
  const recarregarPedidos = pedidosReq.recarregar
  const recarregarEmAberto = emAbertoReq.recarregar
  const recarregarAvisos = avisosReq.recarregar
  useEffect(() => {
    const id = setInterval(() => {
      recarregarPedidos()
      recarregarEmAberto()
      recarregarAvisos()
    }, INTERVALO_PEDIDOS_MS)
    return () => clearInterval(id)
  }, [recarregarPedidos, recarregarEmAberto, recarregarAvisos])

  const avancarPedido = async (pedido) => {
    await pedidosService.avancar(pedido)
    recarregarPedidos()
    recarregarEmAberto()
  }

  // áreas de risco da cidade, para o filtro da fila
  const areasReq = useApi((signal) => areasRiscoService.listar({}, { signal }), [])
  const areasDaCidade = useMemo(
    () => (areasReq.dados ?? []).filter((a) => a.localidade === nomeCidadeAgente),
    [areasReq.dados, nomeCidadeAgente],
  )

  const abrigosReq = useApi(
    (signal) => (ibgeAgente ? abrigosService.doAgente({ ibge: ibgeAgente, situacao: 'ATIVO' }, { signal }) : Promise.resolve([])),
    [ibgeAgente],
  )
  const recarregarAlertas = alertasReq.recarregar
  useEffect(() => {
    const id = setInterval(recarregarAlertas, INTERVALO_ATUALIZACAO_MS)
    return () => clearInterval(id)
  }, [recarregarAlertas])

  // Emitir/encerrar exigem X-Usuario-Id (etapa de autenticação). Até lá, essas ações
  // ficam só na tela, por cima dos dados reais, marcadas como "simulado".
  const [alertasSimulados, setAlertasSimulados] = useState([])
  const [encerradosSimulados, setEncerradosSimulados] = useState(() => new Set())

  const alertas = [
    ...alertasSimulados,
    ...(alertasReq.dados ?? []).map((a) => (encerradosSimulados.has(a.id) ? { ...a, status: 'resolvido', simulado: true } : a)),
  ].filter((a) => alertaDaCidade(a, ibgeAgente))

  const navegar = useCallback((destino) => {
    setView(destino)
    window.scrollTo({ top: 0 })
  }, [])

  // areas: [{ id, nome }] — os ids já estão prontos para o areasRiscoIds do AlertaRequest
  const emitirAlerta = ({ areas, tipo, severidade, instrucao }) => {
    const rotuloTipo = tiposEvento.find((t) => t.id === tipo)?.label ?? 'Outro'
    const id = `simulado-${Date.now()}`
    const local = areas.map((a) => a.nome).join(', ')
    setAlertasSimulados((lista) => [
      {
        id,
        tipo: rotuloTipo,
        local,
        areas,
        nivel_severidade: severidade,
        status: 'ativo',
        minutosAtras: 0,
        dataEmissao: new Date().toISOString(),
        fonte: usuario.orgaoNome,
        instrucao,
        simulado: true,
      },
      ...lista,
    ])
    setModalAlerta(null)
    setAviso(`Alerta de ${rotuloTipo.toLowerCase()} para ${local} criado só nesta tela (ainda não é salvo na API).`)
    navegar('alertas')
  }

  const encerrarAlerta = (id) => {
    if (alertasSimulados.some((a) => a.id === id)) {
      setAlertasSimulados((lista) => lista.map((a) => (a.id === id ? { ...a, status: 'resolvido' } : a)))
      return
    }
    setEncerradosSimulados((atual) => new Set(atual).add(id))
  }

  const abrirModal = (inicial = null) => setModalAlerta({ inicial })

  return (
    <div className="min-h-screen bg-bg text-ink">
      <AgentNavbar view={view} onNavigate={navegar} onLogout={onLogout} />

      <main className="mx-auto max-w-6xl px-4 pb-16 pt-20 sm:px-6">
        <p role="status" aria-live="polite" className={aviso ? 'mb-4 rounded-xl border-2 border-safe bg-safe-soft px-4 py-3 text-base font-bold text-safe-ink' : 'sr-only'}>
          {aviso}
        </p>

        {view === 'painel' && (
          <AgentDashboard
            alertas={alertas}
            carregandoAlertas={alertasReq.carregando && !alertasReq.dados}
            pedidosReq={pedidosReq}
            emAberto={emAbertoReq.dados ?? []}
            filtrosPedidos={filtrosPedidos}
            onFiltrosPedidos={(f) => {
              setFiltrosPedidos(f)
              recarregarEmAberto()
            }}
            areasDaCidade={areasDaCidade}
            avisosReq={avisosReq}
            abrigos={abrigosReq.dados ?? []}
            cidadeAgente={cidadeAgente}
            onTrocarCidade={trocarCidade}
            onAvancarPedido={avancarPedido}
            onNovoAlerta={() => abrirModal()}
            onVerAlertas={() => navegar('alertas')}
            onVerAbrigos={() => navegar('abrigos')}
          />
        )}
        {view === 'alertas' && (
          <AgentAlertList
            alertas={alertas}
            carregando={alertasReq.carregando && !alertasReq.dados}
            erro={alertasReq.erro}
            onTentarNovamente={alertasReq.recarregar}
            onNovoAlerta={() => abrirModal()}
            onEncerrar={encerrarAlerta}
            onVerArea={verArea}
            cidade={cidadeAgente.cidade}
          />
        )}
        {view === 'abrigos' && <ShelterList cidadeAgente={cidadeAgente} onAlterado={abrigosReq.recarregar} />}
        {view === 'historico' && <HistoryList alertas={alertas} cidade={cidadeAgente.cidade} onVerArea={verArea} />}
        {view === 'previsao' && <ForecastPage perfil="agente" onEmitirPreventivo={abrirModal} />}
        {view === 'equipe' && <TeamPage />}
      </main>

      {modalArea}

      {modalAlerta && (
        <NewAlertModal inicial={modalAlerta.inicial} onEmitir={emitirAlerta} onFechar={() => setModalAlerta(null)} />
      )}
    </div>
  )
}
