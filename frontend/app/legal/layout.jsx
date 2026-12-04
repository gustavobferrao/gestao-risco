import Link from 'next/link'
import { ArrowLeft } from 'lucide-react'
import { SafeZoneLogo } from '@/components/safezone-logo'
import { VERSAO_DOCUMENTOS, VIGENCIA_DOCUMENTOS } from './dados-controlador'

/** Moldura das páginas legais (Política de privacidade e Termos de uso). Abertas sem login. */
export default function LegalLayout({ children }) {
  return (
    <div className="min-h-screen bg-bg text-ink">
      <header className="bg-nav text-nav-fg">
        <div className="mx-auto flex max-w-3xl flex-wrap items-center justify-between gap-3 px-4 py-4 sm:px-6">
          <Link href="/" className="flex items-center gap-3">
            <SafeZoneLogo size={44} />
            <span className="text-xl font-extrabold tracking-tight">SafeZone</span>
          </Link>
          <Link
            href="/"
            className="inline-flex min-h-11 items-center gap-2 rounded-lg px-3 text-base font-bold underline underline-offset-4 hover:bg-white/10"
          >
            <ArrowLeft className="size-4" aria-hidden="true" />
            Voltar ao SafeZone
          </Link>
        </div>
        <nav aria-label="Documentos" className="mx-auto flex max-w-3xl gap-4 px-4 pb-3 text-base font-semibold sm:px-6">
          <Link href="/legal/privacidade" className="underline underline-offset-4">
            Política de privacidade
          </Link>
          <Link href="/legal/termos" className="underline underline-offset-4">
            Termos de uso
          </Link>
        </nav>
      </header>

      <main className="mx-auto flex max-w-3xl flex-col gap-8 px-4 py-8 sm:px-6">{children}</main>

      <footer className="mx-auto max-w-3xl px-4 pb-10 text-sm text-ink2 sm:px-6">
        Versão {VERSAO_DOCUMENTOS}, em vigor desde {VIGENCIA_DOCUMENTOS}.
      </footer>
    </div>
  )
}
