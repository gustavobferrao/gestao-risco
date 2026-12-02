'use client'

import { useCallback } from 'react'
import { simulacaoService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { useAuth } from '@/lib/auth-context'

/**
 * Simulação do simpósio, para o morador e para o agente.
 * simulacao: configuração da API (null enquanto carrega; ativa = false fora do evento).
 * emSimulacao: o usuário entrou nela. Ao entrar ou sair, a sessão é atualizada e o
 * app remonta (key em SafeZoneApp), recarregando alertas e áreas do "mundo" certo.
 */
export function useSimulacao() {
  const { usuario, atualizarUsuario } = useAuth()
  const req = useApi((signal) => simulacaoService.configuracao({ signal }), [])
  const simulacao = req.dados ?? null
  const emSimulacao = Boolean(simulacao?.ativa && usuario?.modoSimulacao)

  const entrar = useCallback(async () => atualizarUsuario(await simulacaoService.entrar()), [atualizarUsuario])
  const sair = useCallback(async () => atualizarUsuario(await simulacaoService.sair()), [atualizarUsuario])

  return { simulacao, emSimulacao, entrar, sair }
}
