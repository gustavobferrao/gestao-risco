'use client'

import { GoogleLogin, GoogleOAuthProvider } from '@react-oauth/google'
import { usePrefs } from '@/lib/prefs-context'

const CLIENT_ID = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID ?? ''

// idioma do botão oficial do Google, a partir do idioma do app
const LOCALE = { pt: 'pt-BR', en: 'en', es: 'es' }

/** Sem NEXT_PUBLIC_GOOGLE_CLIENT_ID o login com Google fica desligado (a tela esconde o botão). */
export const googleLoginAtivo = Boolean(CLIENT_ID)

/**
 * Botão oficial "Continuar com o Google" (Google Identity Services).
 * onCredencial recebe o ID token do Google, que vai para POST /api/auth/google.
 */
export function GoogleLoginButton({ onCredencial, onErro }) {
  const { prefs } = usePrefs()
  if (!googleLoginAtivo) return null

  return (
    <GoogleOAuthProvider clientId={CLIENT_ID}>
      <div className="flex min-h-11 justify-center">
        <GoogleLogin
          onSuccess={({ credential }) => (credential ? onCredencial(credential) : onErro())}
          onError={onErro}
          text="continue_with"
          shape="pill"
          size="large"
          width={300}
          theme={prefs.altoContraste ? 'filled_black' : 'outline'}
          locale={LOCALE[prefs.idioma] ?? 'pt-BR'}
        />
      </div>
    </GoogleOAuthProvider>
  )
}
