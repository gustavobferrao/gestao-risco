'use client'

import { useState } from 'react'
import { ArrowLeft, CircleAlert, Eye, EyeOff, KeyRound, ShieldCheck } from 'lucide-react'
import { FloatingField } from '@/components/signup/floating-field'
import { authService } from '@/lib/api/services'
import { cn } from '@/lib/utils'
import { emailValido, erroSenha, forcaSenha } from '@/lib/masks'

const coresForca = ['bg-crit', 'bg-high', 'bg-mid', 'bg-safe']
const PASSOS = { EMAIL: 'email', RESPOSTAS: 'respostas', SENHA: 'senha', PRONTO: 'pronto' }

function Alerta({ children }) {
  return (
    <p role="alert" className="flex items-start gap-2 rounded-xl border-l-4 border-crit bg-crit-soft p-3 text-base font-bold text-crit-ink">
      <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
      {children}
    </p>
  )
}

/**
 * Senha esquecida, sem e-mail: o usuário responde as 3 perguntas que escreveu no
 * cadastro e, se acertar, cria uma senha nova com as mesmas regras do cadastro.
 * Os erros são sempre genéricos (a API não diz se o e-mail existe nem qual resposta errou).
 */
export function RecuperarSenha({ onVoltarLogin }) {
  const [passo, setPasso] = useState(PASSOS.EMAIL)
  const [email, setEmail] = useState('')
  const [perguntas, setPerguntas] = useState([])
  const [respostas, setRespostas] = useState(['', '', ''])
  const [comprovante, setComprovante] = useState('')
  const [senha, setSenha] = useState('')
  const [confirma, setConfirma] = useState('')
  const [mostrar, setMostrar] = useState(false)
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroApi, setErroApi] = useState('')

  const irPara = (novo) => {
    setPasso(novo)
    setTentou(false)
    setErroApi('')
  }

  const enviar = async (acao) => {
    setErroApi('')
    setEnviando(true)
    try {
      await acao()
    } catch (erro) {
      setErroApi(erro.message ?? 'Não foi possível continuar. Tente novamente.')
    } finally {
      setEnviando(false)
    }
  }

  // ---------- passo 1: e-mail ----------
  const erroEmail = emailValido(email) ? undefined : 'Digite um e-mail válido. Exemplo: nome@email.com'
  const buscarPerguntas = (e) => {
    e.preventDefault()
    if (erroEmail) return setTentou(true)
    void enviar(async () => {
      const resposta = await authService.perguntasRecuperacao(email)
      setPerguntas(resposta.perguntas)
      setRespostas(['', '', ''])
      irPara(PASSOS.RESPOSTAS)
    })
  }

  // ---------- passo 2: respostas ----------
  const errosRespostas = respostas.map((r) => (r.trim() ? undefined : 'Responda esta pergunta.'))
  const conferir = (e) => {
    e.preventDefault()
    if (errosRespostas.some(Boolean)) return setTentou(true)
    void enviar(async () => {
      const resposta = await authService.conferirRespostas(email, respostas.map((r) => r.trim()))
      setComprovante(resposta.tokenRedefinicao)
      setSenha('')
      setConfirma('')
      irPara(PASSOS.SENHA)
    })
  }

  // ---------- passo 3: senha nova ----------
  const erroNova = erroSenha(senha)
  const erroConfirma = confirma && confirma === senha ? undefined : 'As senhas não são iguais.'
  const forca = forcaSenha(senha)
  const trocar = (e) => {
    e.preventDefault()
    if (erroNova || erroConfirma) return setTentou(true)
    void enviar(async () => {
      try {
        await authService.redefinirSenha(comprovante, senha)
        irPara(PASSOS.PRONTO)
      } catch (erro) {
        // comprovante vencido (10 minutos) ou já usado: volta para as respostas
        if (erro.status === 401) {
          setRespostas(['', '', ''])
          setPasso(PASSOS.RESPOSTAS)
          setTentou(false)
        }
        throw erro
      }
    })
  }

  const toggle = (
    <button
      type="button"
      onClick={() => setMostrar((v) => !v)}
      aria-label={mostrar ? 'Ocultar senha' : 'Mostrar senha'}
      aria-pressed={mostrar}
      className="flex size-11 items-center justify-center rounded-lg text-ink2 hover:bg-brand-soft"
    >
      {mostrar ? <EyeOff className="size-5" aria-hidden="true" /> : <Eye className="size-5" aria-hidden="true" />}
    </button>
  )

  const botao = (rotulo, rotuloEnviando) => (
    <button
      type="submit"
      disabled={enviando}
      className="flex min-h-14 items-center justify-center gap-2 rounded-xl bg-brand px-6 text-lg font-extrabold text-brand-fg disabled:opacity-60"
    >
      {enviando ? rotuloEnviando : rotulo}
    </button>
  )

  if (passo === PASSOS.PRONTO) {
    return (
      <div className="mx-auto flex max-w-md flex-col items-center gap-4 rounded-2xl border-2 border-safe bg-safe-soft p-8 text-center text-ink">
        <ShieldCheck className="size-14 text-safe-ink" aria-hidden="true" />
        <h1 className="text-3xl font-extrabold">Senha alterada</h1>
        <p className="text-lg">Entre com a senha nova. Por segurança, as sessões abertas em outros aparelhos foram encerradas.</p>
        <button type="button" onClick={onVoltarLogin} className="min-h-14 rounded-xl bg-brand px-8 text-lg font-extrabold text-brand-fg">
          Ir para o login
        </button>
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-md">
      <div className="mb-6 text-center">
        <KeyRound className="mx-auto mb-2 size-10" aria-hidden="true" />
        <h1 className="text-3xl font-extrabold">Esqueci minha senha</h1>
        <p className="mt-2 text-base text-ink2">
          {passo === PASSOS.EMAIL && 'Informe o e-mail da sua conta para ver as suas perguntas de segurança.'}
          {passo === PASSOS.RESPOSTAS && 'Responda as 3 perguntas que você escreveu ao criar a conta.'}
          {passo === PASSOS.SENHA && 'Respostas confirmadas. Crie uma senha nova.'}
        </p>
      </div>

      {passo === PASSOS.EMAIL && (
        <form onSubmit={buscarPerguntas} noValidate className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-4 sm:p-6">
          {erroApi && <Alerta>{erroApi}</Alerta>}
          <FloatingField
            id="recuperar-email"
            label="E-mail"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            error={tentou ? erroEmail : undefined}
          />
          <p className="text-sm text-ink2">Quem entra com o Google recupera o acesso pela própria conta Google.</p>
          {botao('Continuar', 'Buscando...')}
        </form>
      )}

      {passo === PASSOS.RESPOSTAS && (
        <form onSubmit={conferir} noValidate className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-4 sm:p-6">
          {erroApi && <Alerta>{erroApi}</Alerta>}
          {perguntas.map((pergunta, i) => (
            <div key={i} className="flex flex-col gap-2">
              <p id={`recuperar-pergunta-${i}`} className="text-base font-bold">{`${i + 1}. ${pergunta}`}</p>
              <FloatingField
                id={`recuperar-resposta-${i}`}
                label="Sua resposta"
                autoComplete="off"
                maxLength={60}
                value={respostas[i]}
                onChange={(e) => setRespostas((rs) => rs.map((r, j) => (j === i ? e.target.value : r)))}
                error={tentou ? errosRespostas[i] : undefined}
              />
            </div>
          ))}
          <p className="text-sm text-ink2">Maiúsculas, acentos e pontuação não fazem diferença.</p>
          {botao('Confirmar respostas', 'Conferindo...')}
          <button
            type="button"
            onClick={() => irPara(PASSOS.EMAIL)}
            className="inline-flex min-h-11 items-center justify-center gap-2 text-base font-bold underline underline-offset-4"
          >
            <ArrowLeft className="size-4" aria-hidden="true" />
            Usar outro e-mail
          </button>
        </form>
      )}

      {passo === PASSOS.SENHA && (
        <form onSubmit={trocar} noValidate className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-4 sm:p-6">
          {erroApi && <Alerta>{erroApi}</Alerta>}
          <div>
            <FloatingField
              id="recuperar-senha"
              label="Senha nova"
              type={mostrar ? 'text' : 'password'}
              autoComplete="new-password"
              rightSlot={toggle}
              hint="De 8 a 72 caracteres."
              value={senha}
              onChange={(e) => setSenha(e.target.value)}
              error={tentou ? erroNova : undefined}
            />
            {senha && (
              <div role="status" className="mt-2 flex items-center gap-3">
                <div className="flex flex-1 gap-1" aria-hidden="true">
                  {[1, 2, 3, 4].map((n) => (
                    <span key={n} className={cn('h-2 flex-1 rounded-full', n <= forca.nivel ? coresForca[forca.nivel - 1] : 'bg-line')} />
                  ))}
                </div>
                <span className="text-sm font-bold">Força da senha: {forca.rotulo}</span>
              </div>
            )}
          </div>
          <FloatingField
            id="recuperar-confirma"
            label="Confirmar senha nova"
            type={mostrar ? 'text' : 'password'}
            autoComplete="new-password"
            value={confirma}
            onChange={(e) => setConfirma(e.target.value)}
            error={tentou ? erroConfirma : undefined}
          />
          {botao('Salvar senha nova', 'Salvando...')}
        </form>
      )}

      <p className="mt-5 text-center text-base text-ink2">
        Lembrou a senha?{' '}
        <button type="button" onClick={onVoltarLogin} className="font-bold text-ink underline underline-offset-4">
          Entrar
        </button>
      </p>
    </div>
  )
}
