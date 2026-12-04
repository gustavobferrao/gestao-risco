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
import { MinhasPerguntas } from '@/components/seguranca/minhas-perguntas'
import { useCidadeDoAgente } from '@/lib/use-cidade-agente'
import { useDetalheArea } from '@/lib/use-detalhe-area'
import { tiposEvento } from '@/lib/agent-data'
import { SimulacaoCaixa } from '@/components/simulacao-caixa'
import { useSimulacao } from '@/lib/use-simulacao'

const INTERVALO_ATUALIZACAO_MS = 60 * 1000
// pedidos de ajuda chegam a qualquer momento: a fila atualiza mais rápido
const INTERVALO_PEDIDOS_MS = 20 * 1000
const FILTROS_PEDIDOS_INICIAIS = { status: 'ativos', areaId: '' }

// a cidade (região) do agente filtra alertas
const alertaDaCidade = (a, ibge) => !ibge || a.areas.some((ar) => ar.codigoIbge === ibge)

export function AgentApp({ onLogout }) {
  const { usuario } = useAuth()
  const { verArea, modalArea } = useDetalheArea()
  // no modo simulação, a API devolve só as áreas e os alertas da simulação (a faculdade)
  const { simulacao, emSimulacao, entrar: entrarSimulacao, sair: sairSimulacao } = useSimulacao()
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

  // o morador saiu do abrigo: a vaga volta (a lista de abrigos também muda)
  const registrarSaidaAbrigo = async (pedido) => {
    await pedidosService.registrarSaidaAbrigo(pedido.id)
    recarregarPedidos()
    abrigosReq.recarregar()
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

  const alertas = (alertasReq.dados ?? []).filter((a) => alertaDaCidade(a, ibgeAgente))

  const navegar = useCallback((destino) => {
    setView(destino)
    window.scrollTo({ top: 0 })
  }, [])

  // areas: [{ id, nome }] — os ids vão no areasRiscoIds do AlertaRequest.
  // Grava na API; se falhar, o erro sobe para o modal, que continua aberto com o que foi digitado.
  const emitirAlerta = async ({ areas, tipo, severidade, instrucao }) => {
    const rotuloTipo = tiposEvento.find((t) => t.id === tipo)?.label ?? 'Outro'
    await alertasService.emitir({ tipo: rotuloTipo, severidade, areasIds: areas.map((a) => a.id), instrucao })
    setModalAlerta(null)
    setAviso(`Alerta de ${rotuloTipo.toLowerCase()} emitido para ${areas.map((a) => a.nome).join(', ')}.`)
    recarregarAlertas()
    navegar('alertas')
  }

  // o erro (ex.: alerta de outro órgão) sobe para o item, que mostra a mensagem
  const encerrarAlerta = async (alerta) => {
    await alertasService.encerrar(alerta.id)
    setAviso(`Alerta de ${alerta.tipo.toLowerCase()} em ${alerta.local} encerrado.`)
    recarregarAlertas()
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
            onRegistrarSaida={registrarSaidaAbrigo}
            onNovoAlerta={() => abrirModal()}
            onVerAlertas={() => navegar('alertas')}
            onVerAbrigos={() => navegar('abrigos')}
            caixaSimulacao={
              <SimulacaoCaixa
                perfil="agente"
                className="sm:max-w-md"
                simulacao={simulacao}
                emSimulacao={emSimulacao}
                onEntrar={entrarSimulacao}
                onSair={sairSimulacao}
              />
            }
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
            orgaoId={usuario?.orgaoId}
            onVerArea={verArea}
            cidade={cidadeAgente.cidade}
          />
        )}
        {view === 'abrigos' && <ShelterList cidadeAgente={cidadeAgente} onAlterado={abrigosReq.recarregar} />}
        {view === 'historico' && <HistoryList alertas={alertas} cidade={cidadeAgente.cidade} onVerArea={verArea} />}
        {view === 'previsao' && <ForecastPage perfil="agente" onEmitirPreventivo={abrirModal} />}
        {view === 'equipe' && (
          <div className="flex flex-col gap-6">
            <TeamPage />
            <div className="mx-auto w-full max-w-2xl">
              <MinhasPerguntas />
            </div>
          </div>
        )}
      </main>

      {modalArea}

      {modalAlerta && (
        <NewAlertModal
          inicial={modalAlerta.inicial}
          cidade={nomeCidadeAgente}
          onEmitir={emitirAlerta}
          onFechar={() => setModalAlerta(null)}
        />
      )}
    </div>
  )
}
