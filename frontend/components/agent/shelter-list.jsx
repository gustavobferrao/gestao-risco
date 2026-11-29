'use client'

import { useState } from 'react'
import { Search } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { SelectField } from '@/components/agent/fields'
import { ShelterCard } from '@/components/agent/shelter-card'
import { ShelterFormModal } from '@/components/agent/shelter-form-modal'
import { Segmented } from '@/components/form-controls'
import { abrigosService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'

const nomeCidade = (c) => `${c.nome} (${c.uf})`
const normalizar = (t = '') =>
  t
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()

/**
 * Abrigos da cidade em que o agente trabalha: os ativos (com vagas) e os candidatos
 * (escolas, faculdades e ginásios públicos do OpenStreetMap) que ele pode confirmar.
 */
export function ShelterList({ cidadeAgente, onAlterado }) {
  const { cidade, cidades, escolher } = cidadeAgente
  const ibge = cidade?.codigoIbge
  const [aba, setAba] = useState('ATIVO')
  const [busca, setBusca] = useState('')
  const [formulario, setFormulario] = useState(null)
  const [aviso, setAviso] = useState('')

  const req = useApi(
    (signal) => (ibge ? abrigosService.doAgente({ ibge, situacao: aba }, { signal }) : Promise.resolve([])),
    [ibge, aba],
  )
  const abrigos = req.dados ?? []
  const termo = normalizar(busca.trim())
  const visiveis = termo
    ? abrigos.filter((a) => normalizar(`${a.nome} ${a.endereco}`).includes(termo))
    : abrigos

  const salvo = (abrigo, confirmou) => {
    setFormulario(null)
    setAviso(confirmou ? `${abrigo.nome} agora é um abrigo ativo e aparece para os moradores.` : `${abrigo.nome} atualizado.`)
    req.recarregar()
    onAlterado?.()
  }

  return (
    <div className="flex flex-col gap-5">
      <div>
        <h1 className="text-3xl font-extrabold">Abrigos</h1>
        <p className="text-base text-ink2">
          Confirme escolas, faculdades e ginásios como abrigo e mantenha as vagas em dia. Distâncias a partir do centro
          da cidade.
        </p>
      </div>

      <div className="flex flex-col gap-4 md:flex-row md:items-end">
        {cidades.length > 0 && (
          <SelectField
            id="abrigos-cidade"
            label="Cidade"
            value={ibge ?? ''}
            onChange={(e) => escolher(e.target.value)}
            options={cidades.map((c) => ({ value: c.codigoIbge, label: nomeCidade(c) }))}
            className="md:w-72"
          />
        )}
        <Segmented
          legend="Mostrar"
          name="abrigos-aba"
          value={aba}
          onChange={setAba}
          options={[
            { id: 'ATIVO', label: 'Abrigos ativos' },
            { id: 'CANDIDATO', label: 'A confirmar' },
          ]}
        />
      </div>

      <label htmlFor="abrigos-busca" className="relative block md:max-w-md">
        <span className="sr-only">Buscar por nome, rua ou bairro</span>
        <Search className="pointer-events-none absolute left-4 top-1/2 size-5 -translate-y-1/2 text-ink2" aria-hidden="true" />
        <input
          id="abrigos-busca"
          type="search"
          value={busca}
          onChange={(e) => setBusca(e.target.value)}
          placeholder="Buscar por nome, rua ou bairro"
          className="h-12 w-full rounded-xl border-2 border-line-strong bg-surface pl-12 pr-4 text-base text-ink focus:border-brand"
        />
      </label>

      <p role="status" aria-live="polite" className={aviso ? 'rounded-xl border-2 border-safe bg-safe-soft px-4 py-3 text-base font-bold text-safe-ink' : 'sr-only'}>
        {aviso}
      </p>

      {req.erro && <ErroApi erro={req.erro} onTentarNovamente={req.recarregar} />}
      {req.carregando && !req.dados && <Carregando texto="Buscando abrigos…" />}

      {req.dados && visiveis.length === 0 && (
        <p className="rounded-xl bg-surface p-4 text-base text-ink2">
          {termo
            ? 'Nada encontrado com essa busca.'
            : aba === 'ATIVO'
              ? `Nenhum abrigo ativo em ${cidade?.nome}. Confirme um local na aba "A confirmar".`
              : `Não há locais a confirmar em ${cidade?.nome}.`}
        </p>
      )}

      {visiveis.length > 0 && (
        <p className="text-sm font-semibold text-ink2">
          {visiveis.length} {visiveis.length === 1 ? 'local' : 'locais'}
          {aba === 'CANDIDATO' && ' · fonte: OpenStreetMap'}
        </p>
      )}

      <ul className="grid gap-3 md:grid-cols-2">
        {visiveis.map((a) => (
          <ShelterCard key={a.id} abrigo={a} onEditar={(abrigo) => setFormulario(abrigo)} />
        ))}
      </ul>

      {formulario && <ShelterFormModal abrigo={formulario} onSalvo={salvo} onFechar={() => setFormulario(null)} />}
    </div>
  )
}
