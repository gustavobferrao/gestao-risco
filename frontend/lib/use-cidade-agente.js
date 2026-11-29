'use client'

import { useEffect, useState } from 'react'
import { localidadesService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'

const CHAVE_CIDADE_AGENTE = 'safezone.agente.cidadePrevisao'

/**
 * O agente não tem endereço: escolhe a cidade em que está trabalhando (previsão e abrigos).
 * A escolha fica guardada no navegador; sem escolha, Petrópolis, a cidade piloto.
 * Devolve cidade = { nome, uf, codigoIbge, latitude, longitude }.
 */
export function useCidadeDoAgente(ativo = true) {
  const req = useApi((signal) => (ativo ? localidadesService.atendidas({ signal }) : Promise.resolve([])), [ativo])
  const [ibge, setIbge] = useState(null)

  useEffect(() => {
    try {
      setIbge(localStorage.getItem(CHAVE_CIDADE_AGENTE))
    } catch {
      // sem armazenamento: usa a cidade padrão
    }
  }, [])

  const cidades = req.dados ?? []
  const padrao = cidades.find((c) => c.codigoIbge === '3303906') ?? cidades[0]
  const atual = cidades.find((c) => c.codigoIbge === ibge) ?? padrao ?? null

  const escolher = (codigo) => {
    setIbge(codigo)
    try {
      localStorage.setItem(CHAVE_CIDADE_AGENTE, codigo)
    } catch {
      // vale só nesta visita
    }
  }
  const cidade = atual && {
    nome: atual.nome,
    uf: atual.uf,
    codigoIbge: atual.codigoIbge,
    latitude: atual.latitude,
    longitude: atual.longitude,
  }
  return { req, cidades, cidade, escolher }
}
