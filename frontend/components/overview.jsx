import { Home, LifeBuoy, TriangleAlert } from 'lucide-react'
import { AlertList } from '@/components/alert-list'
import { CriticalAlertCard } from '@/components/critical-alert-card'
import { MetricCard } from '@/components/metric-card'
import { LocalizacaoAviso } from '@/components/localizacao-aviso'
import { RiskMap } from '@/components/risk-map'
import { usePrefs } from '@/lib/prefs-context'
import { googleMapsRotaUrl } from '@/lib/maps'
import { severidades } from '@/lib/severity'

function cardAbrigo(abrigo, abrigosReq) {
  if (abrigo) {
    return {
      valor: `${abrigo.distanciaKm.toString().replace('.', ',')} km`,
      legenda: abrigo.referencia
        ? `${abrigo.nome} · distância até ${abrigo.referencia}, área do alerta`
        : `${abrigo.nome} · distância do centro da cidade`,
      href: googleMapsRotaUrl(abrigo),
      acao: `Como chegar até ${abrigo.nome} (abre o Google Maps em nova aba)`,
    }
  }
  if (abrigosReq.carregando) return { valor: '…', legenda: 'Buscando abrigos da cidade' }
  if (abrigosReq.erro) return { valor: '—', legenda: 'Não foi possível buscar abrigos' }
  return { valor: 'Nenhum', legenda: 'Sem abrigo com vagas na cidade' }
}

export function Overview({
  alertas,
  alertasReq,
  abrigo,
  abrigos,
  abrigosReq,
  localizacao,
  onVerArea,
  chamado,
  avisoSeguro,
  erroSeguro,
  onSeguro,
  onDesfazerSeguro,
  onVerChamado,
  caixaSimulacao, // caixa "Entrar na simulação" (só aparece com a simulação ativa)
}) {
  const { t } = usePrefs()
  const ativos = alertas.filter((a) => a.status === 'ativo')
  const critico = ativos.find((a) => a.nivel_severidade === 'critico')
  const abrigoCard = cardAbrigo(abrigo, abrigosReq)
  const carregandoAlertas = alertasReq.carregando && !alertasReq.dados

  const resumo = ['critico', 'alto', 'medio', 'info']
    .map((n) => ({ n, qtd: ativos.filter((a) => a.nivel_severidade === n).length }))
    .filter((x) => x.qtd > 0)
    .map((x) => `${x.qtd} ${severidades[x.n].label.toLowerCase()}`)
    .join(' · ')

  return (
    <div className="flex flex-col gap-5">
      <div>
        <h1 className="text-3xl font-extrabold">Visão geral</h1>
        <p className="text-base text-ink2">
          {localizacao.cidade ? `${localizacao.cidade.nome}, ${localizacao.cidade.uf} · sua região agora` : 'Sua região agora'}
        </p>
        <LocalizacaoAviso localizacao={localizacao} className="mt-2" />
      </div>

      {critico && (
        <CriticalAlertCard
          alerta={critico}
          abrigo={abrigo}
          avisoSeguro={avisoSeguro}
          erro={erroSeguro}
          onSeguro={onSeguro}
          onDesfazer={onDesfazerSeguro}
        />
      )}

      <div className="grid gap-3 md:grid-cols-3 md:gap-4">
        <MetricCard
          rotulo="Alertas na região"
          valor={carregandoAlertas ? '…' : ativos.length}
          legenda={carregandoAlertas ? 'Buscando alertas' : resumo || 'Nenhum alerta ativo'}
          Icon={TriangleAlert}
          tom={critico ? 'critico' : 'seguro'}
        />
        <MetricCard
          rotulo="Abrigo recomendado"
          valor={abrigoCard.valor}
          legenda={abrigoCard.legenda}
          Icon={Home}
          tom="seguro"
          href={abrigoCard.href}
          acao={abrigoCard.acao}
        />
        <MetricCard
          rotulo={t('claim.title')}
          valor={chamado ? chamado.protocolo : t('claim.overviewNone')}
          legenda={chamado ? t(`sosStatus.${chamado.status}`) : t('claim.overviewHint')}
          Icon={LifeBuoy}
          tom="info"
          onClick={chamado ? onVerChamado : undefined}
          acao={t('sos.viewClaim')}
        />
      </div>

      <div className="grid gap-5 lg:grid-cols-3">
        <div className="order-2 lg:order-none lg:col-span-2">
          <RiskMap titulo="Mapa de riscos" abrigos={abrigos} posicao={localizacao.coords} onVerArea={onVerArea} />
        </div>
        <div className="order-1 flex flex-col gap-5 lg:order-none">
          <AlertList
            alertas={alertas}
            carregando={carregandoAlertas}
            erro={alertasReq.erro}
            onTentarNovamente={alertasReq.recarregar}
            onVerArea={onVerArea}
          />
          {caixaSimulacao}
        </div>
      </div>
    </div>
  )
}
