'use client'

import { useState } from 'react'
import { BellRing, CircleAlert, Contrast, Eye, EyeOff, House, LifeBuoy, LogIn, ShieldCheck } from 'lucide-react'
import { GoogleLoginButton, googleLoginAtivo } from '@/components/google-login-button'
import { SafeZoneLogo } from '@/components/safezone-logo'
import { FloatingField } from '@/components/signup/floating-field'
import { useAuth } from '@/lib/auth-context'
import { emailValido } from '@/lib/masks'
import { usePrefs } from '@/lib/prefs-context'
import { cn } from '@/lib/utils'

// O que o SafeZone faz, no painel de apresentação da esquerda
const RECURSOS = [
  { icone: BellRing, texto: 'Alertas da Defesa Civil para as áreas de risco da sua cidade' },
  { icone: House, texto: 'Abrigos mais próximos, com vagas e aceitação de animais' },
  { icone: LifeBuoy, texto: 'Pedido de socorro (SOS) acompanhado até o atendimento' },
  { icone: ShieldCheck, texto: 'Aviso "estou seguro" para a equipe saber quem está bem' },
]

// O perfil (morador ou agente) vem do banco no login: a tela não pergunta.
export function LoginScreen({ onCriarConta, onEsqueciSenha }) {
  const { prefs, atualizar, t } = usePrefs()
  const { entrar: entrarNaApi, entrarComGoogle } = useAuth()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [mostrar, setMostrar] = useState(false)
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroApi, setErroApi] = useState('')

  const erroEmail = emailValido(email) ? undefined : 'Digite um e-mail válido. Exemplo: nome@email.com'
  const erroSenha = senha.length < 1 ? 'Digite sua senha.' : undefined

  const entrar = async (e) => {
    e.preventDefault()
    setErroApi('')
    if (erroEmail || erroSenha) {
      setTentou(true)
      return
    }
    setEnviando(true)
    try {
      // sucesso: o AuthProvider guarda o usuário e o SafeZoneApp troca de tela sozinho
      await entrarNaApi({ email, senha })
    } catch (erro) {
      setErroApi(erro.message ?? 'Não foi possível entrar. Tente novamente.')
      setEnviando(false)
    }
  }

  // sucesso: igual ao login com senha, o SafeZoneApp troca de tela sozinho
  const entrarGoogle = async (idToken) => {
    setErroApi('')
    setEnviando(true)
    try {
      await entrarComGoogle(idToken)
    } catch (erro) {
      setErroApi(erro.message ?? 'Não foi possível entrar com Google. Tente novamente.')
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

  const botaoContraste = (
    <button
      type="button"
      onClick={() => atualizar({ altoContraste: !prefs.altoContraste })}
      aria-pressed={prefs.altoContraste}
      aria-label={t('contrast.toggle')}
      title={t('contrast.toggle')}
      className={cn(
        'flex size-11 shrink-0 items-center justify-center rounded-full border-2 transition-colors',
        prefs.altoContraste ? 'border-nav-fg bg-nav-fg text-nav' : 'border-white/50 text-nav-fg hover:bg-white/15',
      )}
    >
      <Contrast className="size-5" aria-hidden="true" />
    </button>
  )

  return (
    <div className="flex min-h-screen flex-col bg-bg text-ink lg:grid lg:grid-cols-2">
      {/* Apresentação: no celular vira um cabeçalho compacto acima do login */}
      <aside className="relative overflow-hidden bg-nav text-nav-fg">
        {/* detalhe decorativo: ondas de alerta saindo do canto */}
        <div aria-hidden="true" className="pointer-events-none absolute -bottom-40 -left-40 hidden lg:block">
          <div className="size-[34rem] rounded-full border-2 border-white/10" />
          <div className="absolute inset-16 rounded-full border-2 border-white/10" />
          <div className="absolute inset-32 rounded-full border-2 border-white/10" />
        </div>

        <div className="relative flex h-full flex-col gap-6 px-4 py-5 sm:px-6 lg:px-12 lg:py-10 xl:px-16">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <SafeZoneLogo size={56} />
              <span className="text-2xl font-extrabold tracking-tight lg:text-3xl">SafeZone</span>
            </div>
            {botaoContraste}
          </div>

          <div className="flex flex-col gap-4 lg:my-auto lg:max-w-lg lg:gap-8">
            <p className="text-xl font-extrabold leading-tight sm:text-2xl lg:text-4xl">
              Informação clara para agir antes, durante e depois de um desastre.
            </p>
            <p className="hidden text-lg leading-relaxed lg:block">
              O SafeZone reúne alertas, áreas de risco, abrigos e pedidos de ajuda da sua cidade em um só lugar,
              ligando moradores e agentes da Defesa Civil.
            </p>
            <ul className="hidden flex-col gap-4 lg:flex">
              {RECURSOS.map(({ icone: Icone, texto }) => (
                <li key={texto} className="flex items-start gap-3 text-base font-semibold">
                  <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-white/15">
                    <Icone className="size-5" aria-hidden="true" />
                  </span>
                  <span className="pt-2">{texto}</span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </aside>

      <main className="flex flex-1 items-center justify-center px-4 py-10 sm:px-6 lg:min-h-screen lg:px-12">
        <div className="w-full max-w-md">
          <div className="mb-6 text-center">
            <h1 className="text-3xl font-extrabold">Entrar</h1>
            <p className="mt-2 text-base text-ink2">Acesse o painel de alertas e acompanhe os riscos na sua região.</p>
          </div>

          <form
            onSubmit={entrar}
            noValidate
            className="flex flex-col gap-4 rounded-2xl border-2 border-line bg-surface p-4 sm:p-6"
          >
            {erroApi && (
              <p role="alert" className="flex items-start gap-2 rounded-xl border-l-4 border-crit bg-crit-soft p-3 text-base font-bold text-crit-ink">
                <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
                {erroApi}
              </p>
            )}

            {googleLoginAtivo && (
              <>
                <GoogleLoginButton
                  onCredencial={entrarGoogle}
                  onErro={() => setErroApi('Não foi possível entrar com Google. Tente novamente.')}
                />
                <p className="flex items-center gap-3 text-sm font-bold text-ink2" aria-hidden="true">
                  <span className="h-0.5 flex-1 bg-line" />
                  ou entre com e-mail
                  <span className="h-0.5 flex-1 bg-line" />
                </p>
              </>
            )}

            <FloatingField
              id="login-email"
              label="E-mail"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              error={tentou ? erroEmail : undefined}
            />
            <FloatingField
              id="login-senha"
              label="Senha"
              type={mostrar ? 'text' : 'password'}
              autoComplete="current-password"
              rightSlot={toggle}
              value={senha}
              onChange={(e) => setSenha(e.target.value)}
              error={tentou ? erroSenha : undefined}
            />
            <button
              type="button"
              onClick={onEsqueciSenha}
              className="-mt-2 self-end text-base font-bold text-ink underline underline-offset-4"
            >
              Esqueci minha senha
            </button>

            <button
              type="submit"
              disabled={enviando}
              className="flex min-h-14 items-center justify-center gap-2 rounded-xl bg-brand px-6 text-lg font-extrabold text-brand-fg disabled:opacity-60"
            >
              <LogIn className="size-5" aria-hidden="true" />
              {enviando ? 'Entrando...' : 'Entrar'}
            </button>
          </form>

          {googleLoginAtivo && (
            <p className="mt-4 text-center text-sm text-ink2">
              Ao entrar com o Google, você concorda com os{' '}
              <a href="/legal/termos" target="_blank" rel="noopener noreferrer" className="font-bold text-ink underline underline-offset-2">
                Termos de uso
              </a>{' '}
              e a{' '}
              <a href="/legal/privacidade" target="_blank" rel="noopener noreferrer" className="font-bold text-ink underline underline-offset-2">
                Política de privacidade
              </a>
              .
            </p>
          )}

          <p className="mt-5 text-center text-base text-ink2">
            Ainda não tem conta?{' '}
            <button type="button" onClick={onCriarConta} className="font-bold text-ink underline underline-offset-4">
              Criar conta
            </button>
          </p>
        </div>
      </main>
    </div>
  )
}
