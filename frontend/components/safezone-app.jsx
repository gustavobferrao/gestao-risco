'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import { ClaimPage } from '@/components/claim-page'
import { AlertTakeover } from '@/components/alert-takeover'
import { AgentApp } from '@/components/agent/agent-app'
import { ForecastPage } from '@/components/forecast-page'
import { LoginScreen } from '@/components/login-screen'
import { EsqueciSenhaScreen, RedefinirSenhaScreen } from '@/components/recuperar-senha'
import { MapPage } from '@/components/map-page'
import { Navbar } from '@/components/navbar'
import { Overview } from '@/components/overview'
import { PreferencesPage } from '@/components/preferences-page'
import { SimulacaoCaixa } from '@/components/simulacao-caixa'
import { useSimulacao } from '@/lib/use-simulacao'
import { SOSButton } from '@/components/sos-button'
import { SignupFlow } from '@/components/signup/signup-flow'
import { resumoPets } from '@/components/pet-toggle-fields'
import { areaDoAlertaMaisGrave, medirAPartirDe } from '@/lib/api/adapters'
import {
  abrigosService,
  alertasService,
  avisosSeguroService,
  enderecoService,
  pedidosService,
} from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { useAuth } from '@/lib/auth-context'
import { useDetalheArea } from '@/lib/use-detalhe-area'
import { useAlertasDispensados } from '@/lib/use-alertas-dispensados'
import { useLocalizacao } from '@/lib/use-localizacao'

const INTERVALO_ATUALIZACAO_MS = 60 * 1000
// na simulação do simpósio o alerta do agente precisa chegar em segundos
const INTERVALO_SIMULACAO_MS = 5 * 1000
// ordem da tela cheia: o alerta mais grave ainda não visto aparece primeiro
const ORDEM_SEVERIDADE = { critico: 0, alto: 1, medio: 2, info: 3 }
// o chamado muda quando o agente atende: atualiza mais rápido que os alertas
const INTERVALO_CHAMADO_MS = 20 * 1000
// abrigos ativos da cidade: o bastante para achar o mais perto da área do alerta
const LIMITE_ABRIGOS = 50
const AGUARDANDO = new Promise(() => {})
// depois de concluído, a aba "Meu SOS" ainda mostra "Concluído" por este tempo
const MINUTOS_CONCLUIDO_NA_ABA = 60

/**
 * Situação do SOS para o indicador da aba: 'recebido' (aguardando),
 * 'atendimento' (equipe a caminho), 'concluido' (recente) ou null (aba neutra).
 */
function situacaoDoSOS(chamadoAtivo, ultimoChamado) {
  if (chamadoAtivo) return chamadoAtivo.status
  if (
    ultimoChamado?.status === 'concluido' &&
    ultimoChamado.minutosDesdeEncerramento !== null &&
    ultimoChamado.minutosDesdeEncerramento < MINUTOS_CONCLUIDO_NA_ABA
  ) {
    return 'concluido'
  }
  return null
}

function Dashboard({ onLogout }) {
  const [view, setView] = useState('overview')
  const [erroSeguro, setErroSeguro] = useState(null)
  const { verArea, modalArea } = useDetalheArea()
  const { usuario } = useAuth()
  const { foiDispensado, dispensar } = useAlertasDispensados(usuario?.id)

  // simulação do simpósio: a caixa só aparece com ela ativa na API.
  // No modo, o participante "está" no local da simulação (o endereço real não muda).
  const { simulacao, emSimulacao, entrar: entrarSimulacao, sair: sairSimulacao } = useSimulacao()

  // endereço do cadastro: define a cidade de referência (as distâncias partem do centro dela).
  // undefined enquanto carrega; null se o usuário não informou (ou se a busca falhou).
  const enderecoReq = useApi((signal) => enderecoService.buscar({ signal }), [])
  const endereco = enderecoReq.carregando && enderecoReq.dados === null ? undefined : (enderecoReq.dados ?? null)

  const localizacao = useLocalizacao({ endereco, simulacao: emSimulacao ? simulacao : null })
  const ibge = localizacao.cidade?.codigoIbge
  const semLocal = localizacao.origem === 'sem-local'

  const alertasReq = useApi((signal) => alertasService.listar({}, { signal }), [])
  const abrigosReq = useApi(
    // enquanto a cidade não resolve, a busca fica pendente (carregando)
    // sem cidade não há abrigo para indicar: lista vazia e a tela pede a cidade
    (signal) => {
      if (ibge) return abrigosService.daCidade({ ibge, limite: LIMITE_ABRIGOS }, { signal })
      return semLocal ? Promise.resolve([]) : AGUARDANDO
    },
    [ibge, semLocal],
  )

  // aviso de "estou seguro" ainda válido (últimas 24 h), gravado na API; null = sem aviso
  const seguroReq = useApi((signal) => avisosSeguroService.meu({ signal }), [])
  const avisoSeguro = seguroReq.dados
  const seguro = Boolean(avisoSeguro)
  // até saber se já avisou, a tela cheia do alerta crítico espera (não pisca à toa)
  const seguroConhecido = !seguroReq.carregando || seguroReq.dados !== null

  // pedidos de ajuda do morador (o SOS grava na API; o agente atende na fila dele)
  const pedidosReq = useApi((signal) => pedidosService.meus({ signal }), [])
  const recarregarPedidos = pedidosReq.recarregar
  useEffect(() => {
    const id = setInterval(recarregarPedidos, INTERVALO_CHAMADO_MS)
    return () => clearInterval(id)
  }, [recarregarPedidos])
  const pedidos = pedidosReq.dados ?? []
  // "Meu SOS" mostra o pedido em aberto mais recente; sem nenhum, o último encerrado
  const chamadoAtivo = pedidos.find((p) => p.ativo) ?? null
  const chamado = chamadoAtivo ?? pedidos[0] ?? null
  const pedidosAtivos = pedidos.filter((p) => p.ativo).length
  const situacaoSOS = situacaoDoSOS(chamadoAtivo, pedidos[0])

  // alertas são críticos: atualiza periodicamente sem recarregar a página
  // (na simulação, a cada poucos segundos, para o alerta do agente aparecer na hora)
  const recarregarAlertas = alertasReq.recarregar
  useEffect(() => {
    const id = setInterval(recarregarAlertas, emSimulacao ? INTERVALO_SIMULACAO_MS : INTERVALO_ATUALIZACAO_MS)
    return () => clearInterval(id)
  }, [recarregarAlertas, emSimulacao])

  // cancelado = emitido por engano; não aparece para o cidadão.
  // O morador vê só os alertas da cidade dele (sem cidade definida, vê todos).
  const alertas = useMemo(
    () =>
      (alertasReq.dados ?? []).filter(
        (a) => a.status !== 'cancelado' && (!ibge || a.areas.some((ar) => ar.codigoIbge === ibge)),
      ),
    [alertasReq.dados, ibge],
  )

  // Na simulação, os abrigos são medidos a partir do local da simulação (a faculdade).
  // Fora dela, com alerta ativo na cidade, a partir da área do alerta mais grave
  // (é de lá que o morador sai); sem alerta, a partir do centro.
  const coordsSimulacao = emSimulacao ? localizacao.coords : null
  const localSimulacao = emSimulacao ? localizacao.local : null
  const abrigos = useMemo(() => {
    const referencia = coordsSimulacao
      ? { coords: coordsSimulacao, nome: localSimulacao }
      : areaDoAlertaMaisGrave(alertas, ibge)
    return medirAPartirDe(abrigosReq.dados ?? [], referencia)
  }, [abrigosReq.dados, alertas, ibge, coordsSimulacao, localSimulacao])

  const alertaCritico = alertas.find((a) => a.status === 'ativo' && a.nivel_severidade === 'critico')
  const abrigo = abrigos.find((a) => a.recomendado)

  // A tela cheia aparece uma vez por alerta ativo (de qualquer nível): fechar fica salvo
  // no navegador. Com mais de um, o mais grave primeiro. Quem já avisou "estou seguro"
  // depois da emissão (ou respondendo a esse alerta) não a vê de novo.
  const idCritico = alertaCritico?.id
  const alertaTela = useMemo(() => {
    const jaSeguro = (a) =>
      Boolean(avisoSeguro) &&
      (avisoSeguro.alertaId === a.id || new Date(avisoSeguro.dataHora) >= new Date(a.dataEmissao))
    return alertas
      .filter((a) => a.status === 'ativo' && !foiDispensado(a.id) && !jaSeguro(a))
      .sort(
        (x, y) =>
          (ORDEM_SEVERIDADE[x.nivel_severidade] ?? 9) - (ORDEM_SEVERIDADE[y.nivel_severidade] ?? 9) ||
          new Date(y.dataEmissao) - new Date(x.dataEmissao),
      )[0]
  }, [alertas, foiDispensado, avisoSeguro])
  const idTela = alertaTela?.id
  const mostrarTakeover = Boolean(alertaTela) && seguroConhecido
  // Handlers estáveis (useCallback) para o takeover não reconfigurar a cada render.
  const fecharTakeover = useCallback(() => {
    if (idTela !== undefined) dispensar(idTela)
  }, [idTela, dispensar])

  // Grava o aviso de "estou seguro". Respondendo ao alerta crítico, liga o aviso a ele
  // e à área dele na cidade. Em erro, a promessa é rejeitada.
  const recarregarSeguro = seguroReq.recarregar
  const avisarSeguro = useCallback(
    async ({ mensagem, areaId, alertaId } = {}) => {
      setErroSeguro(null)
      await avisosSeguroService.avisar({ mensagem, areaId, codigoIbge: ibge, alertaId })
      recarregarSeguro()
    },
    [ibge, recarregarSeguro],
  )
  // "estou seguro" respondendo a um alerta: liga o aviso a ele e à área dele na cidade
  const avisarSeguroNoAlerta = useCallback(
    async (alerta) => {
      try {
        await avisarSeguro({ alertaId: alerta?.id, areaId: alerta?.areas.find((ar) => ar.codigoIbge === ibge)?.id })
      } catch (e) {
        setErroSeguro(e?.message ?? 'Não foi possível enviar o aviso. Tente de novo.')
      }
    },
    [avisarSeguro, ibge],
  )
  const seguroNoAlerta = useCallback(() => avisarSeguroNoAlerta(alertaCritico), [avisarSeguroNoAlerta, alertaCritico])
  const seguroPeloTakeover = useCallback(async () => {
    await avisarSeguroNoAlerta(alertaTela)
    fecharTakeover()
  }, [avisarSeguroNoAlerta, alertaTela, fecharTakeover])
  const desfazerSeguro = useCallback(async () => {
    if (!avisoSeguro) return
    setErroSeguro(null)
    try {
      await avisosSeguroService.desfazer(avisoSeguro.id)
      recarregarSeguro()
    } catch (e) {
      setErroSeguro(e?.message ?? 'Não foi possível desfazer o aviso. Tente de novo.')
    }
  }, [avisoSeguro, recarregarSeguro])

  const navegar = useCallback((destino) => {
    setView(destino)
    window.scrollTo({ top: 0 })
  }, [])

  // Grava o pedido (ou o aviso de "estou seguro") na API e devolve o protocolo.
  // Em erro, a promessa é rejeitada e o diálogo do SOS mostra a mensagem.
  const abrirChamado = useCallback(
    async ({ tipo, descricao, areaId, pets }) => {
      if (tipo === 'seguro') {
        await avisarSeguro({ mensagem: descricao, areaId, alertaId: idCritico })
        return null
      }
      const petsTexto = resumoPets(pets)
      const pedido = await pedidosService.abrir({
        descricao: petsTexto ? `${descricao} · Com ${petsTexto}` : descricao,
        areaId,
        codigoIbge: ibge,
      })
      recarregarPedidos()
      return pedido.protocolo
    },
    [ibge, recarregarPedidos, avisarSeguro, idCritico],
  )

  const cancelarChamado = useCallback(
    async (id) => {
      await pedidosService.cancelar(id)
      recarregarPedidos()
    },
    [recarregarPedidos],
  )

  return (
    <div className="min-h-screen bg-bg text-ink">
      <Navbar view={view} onNavigate={navegar} onLogout={onLogout} situacaoSOS={situacaoSOS} />

      <main className="mx-auto max-w-6xl px-4 pb-32 pt-20 sm:px-6">
        {view === 'overview' && (
          <Overview
            alertas={alertas}
            alertasReq={alertasReq}
            abrigo={abrigo}
            abrigos={abrigos}
            abrigosReq={abrigosReq}
            localizacao={localizacao}
            onVerArea={verArea}
            chamado={chamadoAtivo}
            avisoSeguro={avisoSeguro}
            erroSeguro={erroSeguro}
            onSeguro={seguroNoAlerta}
            onDesfazerSeguro={desfazerSeguro}
            onVerChamado={() => navegar('claim')}
            caixaSimulacao={
              <SimulacaoCaixa
                simulacao={simulacao}
                emSimulacao={emSimulacao}
                onEntrar={entrarSimulacao}
                onSair={sairSimulacao}
              />
            }
          />
        )}
        {view === 'map' && (
          <MapPage abrigos={abrigos} abrigosReq={abrigosReq} localizacao={localizacao} onVerArea={verArea} />
        )}
        {view === 'forecast' && <ForecastPage perfil="morador" localizacao={localizacao} />}
        {view === 'claim' && (
          <ClaimPage
            chamado={chamado}
            carregando={pedidosReq.carregando && !pedidosReq.dados}
            erro={pedidosReq.erro}
            onTentarNovamente={recarregarPedidos}
            onCancelar={cancelarChamado}
            onAbrirSOS={() => document.querySelector('[data-sos]')?.click()}
          />
        )}
        {view === 'prefs' && <PreferencesPage enderecoReq={enderecoReq} />}
      </main>

      {modalArea}

      <SOSButton
        onSubmit={abrirChamado}
        onVerChamado={() => navegar('claim')}
        pedidosAtivos={pedidosAtivos}
        cidade={localizacao.cidade}
      />

      {mostrarTakeover && (
        <AlertTakeover
          key={idTela}
          alerta={alertaTela}
          abrigo={abrigo}
          simulacao={emSimulacao}
          onRota={fecharTakeover}
          onSeguro={seguroPeloTakeover}
          onFechar={fecharTakeover}
        />
      )}
    </div>
  )
}

export function SafeZoneApp() {
  const { usuario, pronto, sair } = useAuth()
  // só para quem não está logado: login, cadastro, "esqueci a senha" ou "nova senha"
  const [telaPublica, setTelaPublica] = useState('login')
  const [tokenRedefinicao, setTokenRedefinicao] = useState(null)

  // link do e-mail de "esqueci a senha" (?redefinir=<token>): guarda o token só na
  // memória e tira da barra de endereço (não fica no histórico nem vaza em compartilhamento)
  useEffect(() => {
    const url = new URL(window.location.href)
    const token = url.searchParams.get('redefinir')
    if (!token) return
    url.searchParams.delete('redefinir')
    window.history.replaceState(null, '', url.pathname + url.search + url.hash)
    setTokenRedefinicao(token)
    setTelaPublica('redefinir')
  }, [])

  const irPara = useCallback((tela) => {
    setTelaPublica(tela)
    window.scrollTo({ top: 0 })
  }, [])

  const sairDaConta = useCallback(() => {
    sair()
    irPara('login')
  }, [sair, irPara])

  // ainda lendo a sessão salva: não mostra o login por um instante à toa
  if (!pronto) return <div className="min-h-screen bg-bg" aria-busy="true" />

  // a tela é decidida pelo perfil que veio do banco. Entrar ou sair da simulação
  // remonta o app (key): alertas e áreas são recarregados do "mundo" certo.
  const mundo = usuario?.modoSimulacao ? 'simulacao' : 'real'
  if (usuario?.agente) return <AgentApp key={mundo} onLogout={sairDaConta} />
  if (usuario) return <Dashboard key={mundo} onLogout={sairDaConta} />

  if (telaPublica === 'signup') {
    return (
      <main className="min-h-screen bg-bg px-4 py-10 text-ink sm:px-6">
        <SignupFlow onVoltarLogin={() => irPara('login')} />
      </main>
    )
  }

  if (telaPublica === 'esqueci') return <EsqueciSenhaScreen onVoltarLogin={() => irPara('login')} />

  if (telaPublica === 'redefinir' && tokenRedefinicao) {
    return (
      <RedefinirSenhaScreen
        token={tokenRedefinicao}
        onVoltarLogin={() => irPara('login')}
        onPedirNovoLink={() => irPara('esqueci')}
      />
    )
  }

  return <LoginScreen onCriarConta={() => irPara('signup')} onEsqueciSenha={() => irPara('esqueci')} />
}
