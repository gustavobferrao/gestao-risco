'use client'

import { LoaderCircle, MapPin, MapPinOff } from 'lucide-react'
import { SelectField } from '@/components/agent/fields'
import { localidadesService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { cn } from '@/lib/utils'

const nomeCidade = (c) => (c ? `${c.nome}${c.uf ? ` (${c.uf})` : ''}` : '')

function textoOrigem({ origem, cidade, local }, referencia) {
  if (origem === 'simulacao') return `Simulação: você está em ${local}, ${nomeCidade(cidade)}. As distâncias partem daí.`
  if (referencia && (origem === 'cidade-endereco' || origem === 'cidade-escolhida'))
    return `Há alerta ativo em ${referencia}: distâncias a partir dessa área de ${nomeCidade(cidade)}.`
  switch (origem) {
    case 'cidade-endereco':
      return `Distâncias a partir do centro de ${nomeCidade(cidade)}, a cidade do seu endereço.`
    case 'cidade-escolhida':
      return `Distâncias a partir do centro de ${nomeCidade(cidade)}.`
    default:
      return null
  }
}

export function EscolherCidade({ localizacao, rotulo }) {
  const req = useApi((signal) => localidadesService.atendidas({ signal }), [])
  const cidades = req.dados ?? []
  return (
    <SelectField
      id="escolher-cidade"
      label={rotulo}
      value={localizacao.cidade?.codigoIbge ?? ''}
      onChange={(e) => localizacao.escolherCidade(cidades.find((c) => c.codigoIbge === e.target.value) ?? null)}
      options={[
        { value: '', label: req.carregando ? 'Carregando cidades…' : 'Escolha a cidade' },
        ...cidades.map((c) => ({ value: c.codigoIbge, label: nomeCidade(c) })),
      ]}
      className="max-w-sm"
    />
  )
}

/**
 * Diz de onde partem as distâncias (a área do alerta ativo, ou o centro da cidade)
 * e, sem cidade, pede para escolher.
 */
export function LocalizacaoAviso({ localizacao, referencia, className }) {
  const { origem } = localizacao

  if (origem === 'pendente')
    return (
      <p role="status" className={cn('flex items-center gap-2 text-sm text-ink2', className)}>
        <LoaderCircle className="size-4 animate-spin" aria-hidden="true" />
        Carregando a sua cidade…
      </p>
    )

  if (origem === 'sem-local')
    return (
      <div role="alert" className={cn('flex flex-col gap-3 rounded-xl border-l-4 border-high bg-high-soft p-4 text-high-ink', className)}>
        <p className="flex items-start gap-2 text-base font-bold">
          <MapPinOff className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
          Escolha a sua cidade para ver os abrigos. Se preferir, cadastre o seu endereço em Preferências.
        </p>
        <EscolherCidade localizacao={localizacao} rotulo="Sua cidade" />
      </div>
    )

  return (
    <div className={cn('flex flex-col gap-2', className)}>
      <p className="flex items-start gap-2 text-sm text-ink2">
        <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        {textoOrigem(localizacao, referencia)}
      </p>
      {origem === 'cidade-escolhida' && <EscolherCidade localizacao={localizacao} rotulo="Trocar de cidade" />}
    </div>
  )
}
