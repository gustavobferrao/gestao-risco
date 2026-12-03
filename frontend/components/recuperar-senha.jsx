'use client'

import { useState } from 'react'
import { ArrowLeft, CircleAlert, CircleCheck, Eye, EyeOff, KeyRound, Mail } from 'lucide-react'
import { SafeZoneLogo } from '@/components/safezone-logo'
import { FloatingField } from '@/components/signup/floating-field'
import { authService } from '@/lib/api/services'
import { emailValido } from '@/lib/masks'

// Moldura simples das duas telas: logo, título e um cartão centralizado
function Moldura({ titulo, subtitulo, children, rodape }) {
  return (
    <main className="flex min-h-screen items-center justify-center bg-bg px-4 py-10 text-ink sm:px-6">
      <div className="w-full max-w-md">
        <div className="mb-6 flex flex-col items-center gap-3 text-center">
          <SafeZoneLogo size={56} />
          <h1 className="text-3xl font-extrabold">{titulo}</h1>
          {subtitulo && <p className="text-base text-ink2">{subtitulo}</p>}
        </div>
        <div className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-4 sm:p-6">{children}</div>
        {rodape}
      </div>
    </main>
  )
}

function Erro({ children }) {
  return (
    <p role="alert" className="flex items-start gap-2 rounded-xl border-l-4 border-crit bg-crit-soft p-3 text-base font-bold text-crit-ink">
      <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
      {children}
    </p>
  )
}

function Sucesso({ children }) {
  return (
    <p role="status" className="flex items-start gap-2 rounded-xl border-l-4 border-brand bg-brand-soft p-3 text-base font-bold">
      <CircleCheck className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
      {children}
    </p>
  )
}

function VoltarLogin({ onVoltar }) {
  return (
    <p className="mt-5 text-center text-base">
      <button
        type="button"
        onClick={onVoltar}
        className="inline-flex items-center gap-2 font-bold text-ink underline underline-offset-4"
      >
        <ArrowLeft className="size-4" aria-hidden="true" />
        Voltar para o login
      </button>
    </p>
  )
}

const botaoPrincipal =
  'flex min-h-14 items-center justify-center gap-2 rounded-xl bg-brand px-6 text-lg font-extrabold text-brand-fg disabled:opacity-60'

/** Passo 1: pede o e-mail. A resposta é a mesma exista ou não a conta. */
export function EsqueciSenhaScreen({ onVoltarLogin }) {
  const [email, setEmail] = useState('')
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroApi, setErroApi] = useState('')
  const [enviado, setEnviado] = useState('')

  const erroEmail = emailValido(email) ? undefined : 'Digite um e-mail válido. Exemplo: nome@email.com'

  const enviar = async (e) => {
    e.preventDefault()
    setErroApi('')
    if (erroEmail) {
      setTentou(true)
      return
    }
    setEnviando(true)
    try {
      const resposta = await authService.esqueciSenha(email)
      setEnviado(resposta?.mensagem ?? 'Se este e-mail tiver conta, você vai receber um link em alguns minutos.')
    } catch (erro) {
      setErroApi(erro.message ?? 'Não foi possível enviar agora. Tente novamente.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <Moldura
      titulo="Esqueci minha senha"
      subtitulo="Digite o e-mail da sua conta. Vamos enviar um link para você criar uma nova senha."
      rodape={<VoltarLogin onVoltar={onVoltarLogin} />}
    >
      {enviado ? (
        <>
          <Sucesso>{enviado}</Sucesso>
          <p className="text-base text-ink2">
            O link vale por 30 minutos. Não chegou? Confira a caixa de spam ou peça de novo daqui a pouco.
          </p>
        </>
      ) : (
        <form onSubmit={enviar} noValidate className="flex flex-col gap-4">
          {erroApi && <Erro>{erroApi}</Erro>}
          <FloatingField
            id="esqueci-email"
            label="E-mail"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            error={tentou ? erroEmail : undefined}
          />
          <button type="submit" disabled={enviando} className={botaoPrincipal}>
            <Mail className="size-5" aria-hidden="true" />
            {enviando ? 'Enviando...' : 'Enviar link'}
          </button>
        </form>
      )}
    </Moldura>
  )
}

/** Passo 2: aberto pelo link do e-mail (?redefinir=<token>). */
export function RedefinirSenhaScreen({ token, onVoltarLogin, onPedirNovoLink }) {
  const [senha, setSenha] = useState('')
  const [confirma, setConfirma] = useState('')
  const [mostrar, setMostrar] = useState(false)
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroApi, setErroApi] = useState('')
  const [linkInvalido, setLinkInvalido] = useState(false)
  const [concluido, setConcluido] = useState(false)

  const erroSenha =
    senha.length < 8 ? 'A senha precisa ter pelo menos 8 caracteres.' : senha.length > 72 ? 'Use no máximo 72 caracteres.' : undefined
  const erroConfirma = confirma !== senha ? 'As senhas não são iguais.' : undefined

  const salvar = async (e) => {
    e.preventDefault()
    setErroApi('')
    if (erroSenha || erroConfirma) {
      setTentou(true)
      return
    }
    setEnviando(true)
    try {
      await authService.redefinirSenha({ token, novaSenha: senha })
      setConcluido(true)
    } catch (erro) {
      setLinkInvalido(erro.status === 422)
      setErroApi(erro.message ?? 'Não foi possível trocar a senha. Tente novamente.')
    } finally {
      setEnviando(false)
    }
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

  if (concluido) {
    return (
      <Moldura titulo="Senha alterada">
        <Sucesso>Pronto! Sua senha foi alterada. Entre com a nova senha.</Sucesso>
        <button type="button" onClick={onVoltarLogin} className={botaoPrincipal}>
          Ir para o login
        </button>
      </Moldura>
    )
  }

  return (
    <Moldura
      titulo="Criar nova senha"
      subtitulo="Escolha uma senha que você não usa em outros sites."
      rodape={<VoltarLogin onVoltar={onVoltarLogin} />}
    >
      <form onSubmit={salvar} noValidate className="flex flex-col gap-4">
        {erroApi && <Erro>{erroApi}</Erro>}
        {linkInvalido && (
          <button type="button" onClick={onPedirNovoLink} className="self-start text-base font-bold underline underline-offset-4">
            Pedir um novo link
          </button>
        )}
        <FloatingField
          id="nova-senha"
          label="Nova senha"
          type={mostrar ? 'text' : 'password'}
          autoComplete="new-password"
          rightSlot={toggle}
          hint="Mínimo de 8 caracteres."
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
          error={tentou ? erroSenha : undefined}
        />
        <FloatingField
          id="confirma-nova-senha"
          label="Confirmar nova senha"
          type={mostrar ? 'text' : 'password'}
          autoComplete="new-password"
          value={confirma}
          onChange={(e) => setConfirma(e.target.value)}
          error={tentou ? erroConfirma : undefined}
        />
        <button type="submit" disabled={enviando} className={botaoPrincipal}>
          <KeyRound className="size-5" aria-hidden="true" />
          {enviando ? 'Salvando...' : 'Salvar nova senha'}
        </button>
      </form>
    </Moldura>
  )
}
