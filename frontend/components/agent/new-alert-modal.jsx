'use client'

import { useEffect, useState } from 'react'
import { Check, CircleAlert, Megaphone } from 'lucide-react'
import { AlertBadge } from '@/components/alert-badge'
import { Carregando, ErroApi } from '@/components/api-state'
import { Modal } from '@/components/agent/modal'
import { TextAreaField } from '@/components/agent/fields'
import { Segmented } from '@/components/form-controls'
import { areasRiscoService } from '@/lib/api/services'
import { useApi } from '@/lib/api/use-api'
import { cn } from '@/lib/utils'
import { categoriasEvento, niveisSeveridade, tiposEvento } from '@/lib/agent-data'

const rotuloNivelArea = (nivel) => (nivel === 'info' ? 'BAIXO' : undefined)

/** Tipo de evento em dois passos: a categoria (com ícone) e, dentro dela, o tipo. */
function SeletorTipo({ tipo, onChange }) {
  const categoriaAtual = tiposEvento.find((t) => t.id === tipo)?.categoria ?? 'outro'
  const categoria = categoriasEvento.find((c) => c.id === categoriaAtual)
  return (
    <div className="flex flex-col gap-3">
      <fieldset>
        <legend className="mb-2 text-base font-semibold text-ink">Categoria do evento</legend>
        <div role="radiogroup" aria-label="Categoria do evento" className="grid grid-cols-2 gap-2 sm:grid-cols-3">
          {categoriasEvento.map(({ id, label, Icon, tipos }) => {
            const ativo = id === categoriaAtual
            return (
              <button
                key={id}
                type="button"
                role="radio"
                aria-checked={ativo}
                // trocar de categoria já escolhe o primeiro tipo dela
                onClick={() => !ativo && onChange(tipos[0].id)}
                className={cn(
                  'flex min-h-14 items-center gap-2.5 rounded-xl border-2 px-3 text-left text-base font-semibold transition-colors',
                  ativo ? 'border-brand bg-brand text-brand-fg' : 'border-line-strong bg-surface text-ink hover:bg-brand-soft',
                )}
              >
                <Icon className="size-5 shrink-0" aria-hidden="true" />
                {label}
              </button>
            )
          })}
        </div>
      </fieldset>
      {categoria.tipos.length > 1 && (
        <Segmented legend="Tipo de evento" name="tipo-evento" value={tipo} onChange={onChange} options={categoria.tipos} />
      )}
    </div>
  )
}

/** Seleção múltipla de áreas: o AlertaRequest da API aceita várias (areasRiscoIds). */
function SeletorAreas({ areasReq, cidade, selecionadas, onAlternar, erro }) {
  // só as áreas da cidade escolhida no Painel (a região do agente)
  const areas = (areasReq.dados ?? [])
    .filter((a) => !cidade || a.localidade === cidade).sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'))

  let conteudo
  if (areasReq.carregando && !areasReq.dados) {
    conteudo = <Carregando texto="Carregando áreas de risco…" />
  } else if (areasReq.erro) {
    conteudo = <ErroApi erro={areasReq.erro} onTentarNovamente={areasReq.recarregar} />
  } else if (areas.length === 0) {
    conteudo = <p className="rounded-xl bg-bg p-4 text-base font-semibold text-ink2">Nenhuma área de risco cadastrada{cidade ? ` em ${cidade}` : ''}.</p>
  } else {
    conteudo = (
      <ul className={cn('flex max-h-64 flex-col gap-2 overflow-y-auto rounded-xl border-2 p-2', erro ? 'border-crit' : 'border-line-strong')}>
        {areas.map((a) => {
          const marcada = selecionadas.has(a.id)
          const id = `alerta-area-${a.id}`
          return (
            <li key={a.id}>
              <label
                htmlFor={id}
                className={cn(
                  'flex min-h-12 cursor-pointer items-center gap-3 rounded-lg border-2 px-3 py-2',
                  marcada ? 'border-brand bg-brand-soft' : 'border-transparent hover:bg-brand-soft',
                )}
              >
                <input
                  id={id}
                  type="checkbox"
                  checked={marcada}
                  onChange={() => onAlternar(a.id)}
                  className="size-5 shrink-0 accent-[var(--sz-brand)]"
                />
                <span className="min-w-0 flex-1">
                  <span className="block text-base font-bold leading-snug">{a.nome}</span>
                  <span className="block text-sm text-ink2">
                    {a.localidade}
                    {a.alertasAtivos > 0 && ` · ${a.alertasAtivos} alerta(s) ativo(s)`}
                  </span>
                </span>
                <AlertBadge nivel={a.nivel} rotulo={rotuloNivelArea(a.nivel)} className="shrink-0" />
              </label>
            </li>
          )
        })}
      </ul>
    )
  }

  return (
    <fieldset aria-describedby={erro ? 'alerta-areas-erro' : undefined}>
      <legend className="mb-1.5 text-base font-semibold text-ink">
        Áreas de risco afetadas{cidade ? ` em ${cidade}` : ''}
        {selecionadas.size > 0 && <span className="ml-2 text-sm font-bold text-ink2">({selecionadas.size} selecionada(s))</span>}
      </legend>
      {conteudo}
      {erro && (
        <p id="alerta-areas-erro" role="alert" className="mt-1.5 flex items-start gap-1.5 text-sm font-semibold text-crit-ink">
          <CircleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          {erro}
        </p>
      )}
    </fieldset>
  )
}

export function NewAlertModal({ inicial, cidade, onEmitir, onFechar }) {
  const areasReq = useApi((signal) => areasRiscoService.listar({}, { signal }), [])
  const [selecionadas, setSelecionadas] = useState(() => new Set(inicial?.areasIds ?? []))
  const [tipo, setTipo] = useState(inicial?.tipo ?? 'alagamento')
  const [severidade, setSeveridade] = useState(inicial?.severidade ?? 'alto')
  const [instrucao, setInstrucao] = useState(inicial?.instrucao ?? '')
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroEnvio, setErroEnvio] = useState(null)

  // sugestão da previsão vem com o nome da cidade do aviso: pré-seleciona as áreas
  // de risco dessa cidade (ou a área com esse nome, se houver)
  const nomeSugerido = inicial?.area
  const areasCarregadas = areasReq.dados
  useEffect(() => {
    if (!nomeSugerido || !areasCarregadas) return
    const alvo = nomeSugerido.toLowerCase()
    const encontradas = areasCarregadas.filter((a) => a.nome.toLowerCase() === alvo || a.localidade?.toLowerCase() === alvo)
    if (encontradas.length > 0)
      setSelecionadas((atual) => new Set([...atual, ...encontradas.map((a) => a.id)]))
  }, [nomeSugerido, areasCarregadas])

  const alternarArea = (id) =>
    setSelecionadas((atual) => {
      const nova = new Set(atual)
      if (nova.has(id)) nova.delete(id)
      else nova.add(id)
      return nova
    })

  const erroAreas = selecionadas.size === 0 ? 'Selecione ao menos uma área de risco.' : undefined
  const erroInstrucao = instrucao.trim().length < 10 ? 'Escreva uma instrução com pelo menos 10 caracteres.' : undefined

  const enviar = async (e) => {
    e.preventDefault()
    if (enviando) return
    if (erroAreas || erroInstrucao) {
      setTentou(true)
      return
    }
    const areas = (areasReq.dados ?? []).filter((a) => selecionadas.has(a.id)).map((a) => ({ id: a.id, nome: a.nome }))
    setEnviando(true)
    setErroEnvio(null)
    try {
      await onEmitir({ areas, tipo, severidade, instrucao: instrucao.trim() })
    } catch (erro) {
      // o modal continua aberto com tudo o que foi preenchido
      setErroEnvio(erro?.message ?? 'Não foi possível emitir o alerta. Tente novamente.')
      setEnviando(false)
    }
  }

  return (
    <Modal
      titulo="Emitir novo alerta"
      descricao="O alerta será enviado para os moradores das áreas selecionadas."
      onFechar={onFechar}
    >
      <form onSubmit={enviar} noValidate className="flex flex-col gap-5">
        <SeletorAreas
          areasReq={areasReq}
          cidade={cidade}
          selecionadas={selecionadas}
          onAlternar={alternarArea}
          erro={tentou ? erroAreas : undefined}
        />

        <SeletorTipo tipo={tipo} onChange={setTipo} />

        <fieldset>
          <legend className="mb-2 text-base font-semibold text-ink">Nível de severidade</legend>
          <div role="radiogroup" aria-label="Nível de severidade" className="grid grid-cols-2 gap-2">
            {niveisSeveridade.map((nivel) => {
              const ativo = nivel === severidade
              return (
                <button
                  key={nivel}
                  type="button"
                  role="radio"
                  aria-checked={ativo}
                  onClick={() => setSeveridade(nivel)}
                  className={cn(
                    'flex min-h-14 items-center justify-between gap-2 rounded-xl border-2 px-3 transition-colors',
                    ativo ? 'border-brand bg-brand-soft' : 'border-line-strong bg-surface hover:bg-brand-soft',
                  )}
                >
                  <AlertBadge nivel={nivel} />
                  {ativo && <Check className="size-5 shrink-0 text-ink" aria-hidden="true" />}
                </button>
              )
            })}
          </div>
        </fieldset>

        <TextAreaField
          id="alerta-instrucao"
          label="Instrução para os moradores"
          placeholder="Ex.: Deixe a área imediatamente e siga para o abrigo mais próximo."
          hint="Os moradores das áreas veem esta instrução no alerta."
          maxLength={500}
          value={instrucao}
          onChange={(e) => setInstrucao(e.target.value)}
          error={tentou ? erroInstrucao : undefined}
        />

        {erroEnvio && (
          <p role="alert" className="flex items-start gap-1.5 rounded-xl border-2 border-crit bg-crit-soft px-4 py-3 text-base font-bold text-crit-ink">
            <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
            {erroEnvio}
          </p>
        )}

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <button
            type="button"
            onClick={onFechar}
            className="min-h-12 rounded-xl border-2 border-line-strong px-5 text-base font-bold text-ink hover:bg-brand-soft"
          >
            Cancelar
          </button>
          <button
            type="submit"
            disabled={enviando}
            className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-crit px-5 text-base font-extrabold text-white disabled:opacity-60"
          >
            <Megaphone className="size-5" aria-hidden="true" />
            {enviando ? 'Emitindo…' : 'Emitir alerta'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
