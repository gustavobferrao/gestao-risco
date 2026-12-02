'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'

// Só o enquadramento inicial do mapa enquanto não há cidade (centro de São Paulo).
// Nunca é usado como posição do usuário nem para calcular distâncias.
export const CENTRO_INICIAL_MAPA = { lat: -23.5505, lng: -46.6333 }

// Cidade escolhida na tela quando o usuário não tem endereço (fica no navegador).
const CHAVE_CIDADE = 'safezone.cidadeEscolhida'

function lerCidadeEscolhida() {
  try {
    const bruto = localStorage.getItem(CHAVE_CIDADE)
    return bruto ? JSON.parse(bruto) : null
  } catch {
    return null
  }
}

const ponto = (lat, lng) => (lat == null || lng == null ? null : { lat: Number(lat), lng: Number(lng) })

/**
 * Cidade de referência do usuário. O SafeZone não usa a localização do aparelho:
 * as distâncias partem do centro (sede) da cidade, nesta ordem:
 *   0. na simulação do simpósio, o local da simulação ('simulacao'); o endereço real não muda
 *   1. cidade do endereço cadastrado ('cidade-endereco')
 *   2. cidade escolhida na tela ('cidade-escolhida')
 *   3. nada: a tela pede para escolher a cidade ('sem-local')
 * Enquanto o endereço ainda está carregando, origem = 'pendente'.
 *
 * @param {{ endereco?: object|null, simulacao?: object|null }} opcoes
 *   endereco: EnderecoUsuarioResponse (undefined = ainda carregando)
 *   simulacao: SimulacaoResponse quando o usuário está na simulação; senão null
 * @returns {{ coords, origem, cidade, local?, escolherCidade }}
 *   coords = centro da cidade (ou o local da simulação); cidade = { nome, uf, codigoIbge } quando conhecida
 */
export function useLocalizacao({ endereco, simulacao = null } = {}) {
  const [cidadeEscolhida, setCidadeEscolhida] = useState(null)

  // localStorage só existe no navegador: lê depois de montar
  useEffect(() => {
    setCidadeEscolhida(lerCidadeEscolhida())
  }, [])

  const escolherCidade = useCallback((localidade) => {
    const cidade = localidade && {
      nome: localidade.nome,
      uf: localidade.uf,
      codigoIbge: localidade.codigoIbge,
      lat: Number(localidade.latitude),
      lng: Number(localidade.longitude),
    }
    try {
      if (cidade) localStorage.setItem(CHAVE_CIDADE, JSON.stringify(cidade))
      else localStorage.removeItem(CHAVE_CIDADE)
    } catch {
      // navegador sem armazenamento: a escolha vale só nesta visita
    }
    setCidadeEscolhida(cidade)
  }, [])

  return useMemo(() => {
    if (simulacao) {
      return {
        coords: ponto(simulacao.latitude, simulacao.longitude),
        origem: 'simulacao',
        cidade: { nome: simulacao.cidade, uf: simulacao.uf, codigoIbge: simulacao.codigoIbge },
        local: simulacao.local,
        escolherCidade,
      }
    }

    if (endereco === undefined) return { coords: null, origem: 'pendente', cidade: null, escolherCidade }

    if (endereco) {
      return {
        coords: ponto(endereco.cidadeLatitude, endereco.cidadeLongitude),
        origem: 'cidade-endereco',
        cidade: { nome: endereco.cidade, uf: endereco.uf, codigoIbge: endereco.codigoIbge },
        escolherCidade,
      }
    }

    if (cidadeEscolhida) {
      return {
        coords: ponto(cidadeEscolhida.lat, cidadeEscolhida.lng),
        origem: 'cidade-escolhida',
        cidade: { nome: cidadeEscolhida.nome, uf: cidadeEscolhida.uf, codigoIbge: cidadeEscolhida.codigoIbge },
        escolherCidade,
      }
    }

    return { coords: null, origem: 'sem-local', cidade: null, escolherCidade }
  }, [endereco, simulacao, cidadeEscolhida, escolherCidade])
}
