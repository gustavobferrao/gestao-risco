'use client'

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { definirSessao } from '@/lib/api/client'
import { authService } from '@/lib/api/services'

// Sessão guardada no navegador para sobreviver ao recarregar a página:
// o token do SafeZone (a API só confia nele) e os dados do usuário para a tela.
const CHAVE_STORAGE = 'safezone.sessao'
// formato antigo (sem token, do tempo do X-Usuario-Id): é descartado
const CHAVE_STORAGE_ANTIGA = 'safezone.usuario'

const AuthContext = createContext(null)

function iniciaisDe(nome = '') {
  // só palavras que começam com letra: "Ana (teste)" vira "A", não "A("
  const partes = nome.trim().split(/\s+/).filter((p) => /^\p{L}/u.test(p))
  const primeira = partes[0]?.[0] ?? ''
  const ultima = partes.length > 1 ? partes.at(-1)[0] : ''
  return (primeira + ultima).toUpperCase()
}

/** UsuarioResponse da API -> usuário da sessão */
function paraSessao(u) {
  return {
    id: u.id,
    nome: u.nome,
    email: u.email,
    telefone: u.telefone,
    perfil: u.perfil, // 'CIDADAO' | 'AGENTE' (vem do banco, nunca da tela)
    orgaoId: u.orgaoId,
    orgaoNome: u.orgaoNome,
    orgaoCodigoIbge: u.orgaoCodigoIbge ?? null, // cidade do órgão (região do agente)
    iniciais: iniciaisDe(u.nome),
    agente: u.perfil === 'AGENTE',
    modoSimulacao: Boolean(u.modoSimulacao), // entrou na simulação do simpósio
  }
}

/** Instante (ms) em que o token vence, lido do próprio JWT; null se não der para ler. */
function venceEm(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const { exp } = JSON.parse(atob(payload))
    return typeof exp === 'number' ? exp * 1000 : null
  } catch {
    return null
  }
}

/** Sessão salva ainda válida, ou null (sem sessão, formato antigo ou token vencido). */
function lerStorage() {
  localStorage.removeItem(CHAVE_STORAGE_ANTIGA)
  try {
    const salvo = JSON.parse(localStorage.getItem(CHAVE_STORAGE))
    if (!salvo?.token || !salvo.usuario?.id) return null
    const vence = venceEm(salvo.token)
    return vence && vence > Date.now() ? salvo : null
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
  const [usuario, setUsuario] = useState(null)
  const [pronto, setPronto] = useState(false) // evita piscar a tela de login ao recarregar

  const sair = useCallback(() => {
    definirSessao()
    localStorage.removeItem(CHAVE_STORAGE)
    setUsuario(null)
  }, [])

  // o cliente HTTP precisa do token ANTES de as telas logadas buscarem dados.
  // resposta = { token, usuario } (login, cadastro ou Google)
  const iniciarSessao = useCallback(
    ({ token, usuario: dadosApi }) => {
      const usuarioSessao = paraSessao(dadosApi)
      definirSessao({ token, aoPerderSessao: sair })
      localStorage.setItem(CHAVE_STORAGE, JSON.stringify({ token, usuario: usuarioSessao }))
      setUsuario(usuarioSessao)
      return usuarioSessao
    },
    [sair],
  )

  useEffect(() => {
    const salvo = lerStorage()
    if (salvo) {
      definirSessao({ token: salvo.token, aoPerderSessao: sair })
      setUsuario(salvo.usuario)
    } else {
      localStorage.removeItem(CHAVE_STORAGE)
    }
    setPronto(true)
  }, [sair])

  const entrar = useCallback(
    async ({ email, senha }) => iniciarSessao(await authService.login({ email, senha })),
    [iniciarSessao],
  )

  // dados do usuário mudaram na API (ex.: entrou/saiu da simulação): mantém o token
  const atualizarUsuario = useCallback((dadosApi) => {
    const usuarioSessao = paraSessao(dadosApi)
    try {
      const salvo = JSON.parse(localStorage.getItem(CHAVE_STORAGE))
      if (salvo?.token) localStorage.setItem(CHAVE_STORAGE, JSON.stringify({ ...salvo, usuario: usuarioSessao }))
    } catch {
      // sem armazenamento: vale só nesta visita
    }
    setUsuario(usuarioSessao)
    return usuarioSessao
  }, [])

  const entrarComGoogle = useCallback(
    async (idToken) => iniciarSessao(await authService.google(idToken)),
    [iniciarSessao],
  )

  const valor = useMemo(
    () => ({ usuario, pronto, entrar, entrarComGoogle, iniciarSessao, atualizarUsuario, sair }),
    [usuario, pronto, entrar, entrarComGoogle, iniciarSessao, atualizarUsuario, sair],
  )

  return <AuthContext.Provider value={valor}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth precisa estar dentro de AuthProvider')
  return ctx
}
