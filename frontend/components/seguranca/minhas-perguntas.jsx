'use client'

import { useState } from 'react'
import { CircleAlert, CircleCheck, Eye, EyeOff, Pencil, ShieldAlert } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'
import { CamposPerguntas } from '@/components/seguranca/campos-perguntas'
import { FloatingField } from '@/components/signup/floating-field'
import { perguntasSegurancaService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { PERGUNTAS_VAZIAS, validarPerguntas } from '@/lib/masks'

/**
 * Seção "Perguntas de segurança" (Preferências do morador e Equipe do agente).
 * Contas só do Google não veem a seção. Quem ainda não cadastrou vê um aviso.
 */
export function MinhasPerguntas() {
  const req = useApi((signal) => perguntasSegurancaService.buscar({ signal }), [])
  const [editando, setEditando] = useState(false)
  const [perguntas, setPerguntas] = useState(PERGUNTAS_VAZIAS)
  const [senhaAtual, setSenhaAtual] = useState('')
  const [mostrar, setMostrar] = useState(false)
  const [tentou, setTentou] = useState(false)
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState('')
  const [aviso, setAviso] = useState('')

  const situacao = req.dados
  if (req.carregando && !situacao) return <Carregando texto="Carregando perguntas de segurança…" />
  if (req.erro && !situacao) return <ErroApi erro={req.erro} onTentarNovamente={req.recarregar} />
  if (!situacao?.disponivel) return null

  const { itens } = validarPerguntas(perguntas)
  const erroSenhaAtual = senhaAtual ? undefined : 'Digite sua senha atual.'

  const abrir = () => {
    setPerguntas(PERGUNTAS_VAZIAS)
    setSenhaAtual('')
    setTentou(false)
    setErro('')
    setAviso('')
    setEditando(true)
  }

  const salvar = async (e) => {
    e.preventDefault()
    if (itens || erroSenhaAtual) return setTentou(true)
    setSalvando(true)
    setErro('')
    try {
      await perguntasSegurancaService.salvar(senhaAtual, perguntas)
      setEditando(false)
      setAviso('Perguntas de segurança salvas.')
      req.recarregar()
    } catch (falha) {
      setErro(falha.message ?? 'Não foi possível salvar. Tente novamente.')
    } finally {
      setSalvando(false)
    }
  }

  return (
    <section aria-labelledby="perguntas-seguranca-titulo" className="rounded-2xl border-2 border-line bg-surface p-4 text-ink sm:p-6">
      <h2 id="perguntas-seguranca-titulo" className="mb-4 text-xl font-extrabold">
        Perguntas de segurança
      </h2>

      {aviso && (
        <p role="status" className="mb-4 flex items-center gap-2 rounded-xl bg-safe-soft p-3 text-base font-bold text-safe-ink">
          <CircleCheck className="size-5 shrink-0" aria-hidden="true" />
          {aviso}
        </p>
      )}

      {!editando && !situacao.configuradas && (
        <div className="mb-4 flex items-start gap-3 rounded-xl border-l-4 border-high bg-high-soft p-3 text-base font-semibold">
          <ShieldAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
          <p>Você ainda não cadastrou suas perguntas. Sem elas, não dá para recuperar a senha se você esquecer.</p>
        </div>
      )}

      {!editando && situacao.configuradas && (
        <ol className="mb-4 flex list-decimal flex-col gap-1 pl-6 text-base font-semibold">
          {situacao.perguntas.map((p) => (
            <li key={p}>{p}</li>
          ))}
        </ol>
      )}

      {!editando && (
        <button
          type="button"
          onClick={abrir}
          className="inline-flex min-h-12 items-center gap-2 rounded-xl border-2 border-line-strong px-4 text-base font-bold"
        >
          <Pencil className="size-4" aria-hidden="true" />
          {situacao.configuradas ? 'Trocar perguntas' : 'Cadastrar perguntas'}
        </button>
      )}

      {editando && (
        <form onSubmit={salvar} noValidate className="flex flex-col gap-4">
          <CamposPerguntas
            idPrefixo="prefs"
            valores={perguntas}
            erros={tentou ? (itens ?? []) : []}
            onChange={(i, campo, valor) =>
              setPerguntas((ps) => ps.map((p, j) => (j === i ? { ...p, [campo]: valor } : p)))
            }
          />
          <FloatingField
            id="prefs-senha-atual"
            label="Sua senha atual"
            type={mostrar ? 'text' : 'password'}
            autoComplete="current-password"
            value={senhaAtual}
            onChange={(e) => setSenhaAtual(e.target.value)}
            error={tentou ? erroSenhaAtual : undefined}
            rightSlot={
              <button
                type="button"
                onClick={() => setMostrar((v) => !v)}
                aria-label={mostrar ? 'Ocultar senha' : 'Mostrar senha'}
                aria-pressed={mostrar}
                className="flex size-11 items-center justify-center rounded-lg text-ink2 hover:bg-brand-soft"
              >
                {mostrar ? <EyeOff className="size-5" aria-hidden="true" /> : <Eye className="size-5" aria-hidden="true" />}
              </button>
            }
          />
          {erro && (
            <p role="alert" className="flex items-start gap-2 rounded-xl border-l-4 border-crit bg-crit-soft p-3 text-base font-bold text-crit-ink">
              <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
              {erro}
            </p>
          )}
          <div className="flex flex-col-reverse gap-3 sm:flex-row">
            <button
              type="button"
              onClick={() => setEditando(false)}
              disabled={salvando}
              className="min-h-12 rounded-xl border-2 border-line-strong px-5 text-base font-bold disabled:opacity-60"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={salvando}
              className="min-h-12 flex-1 rounded-xl bg-brand px-5 text-base font-extrabold text-brand-fg disabled:opacity-60"
            >
              {salvando ? 'Salvando...' : 'Salvar perguntas'}
            </button>
          </div>
        </form>
      )}
    </section>
  )
}
