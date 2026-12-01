import { Phone, ShieldCheck } from 'lucide-react'
import { Carregando, ErroApi } from '@/components/api-state'

const telefoneFormatado = (t = '') =>
  t.length === 11 ? `(${t.slice(0, 2)}) ${t.slice(2, 7)}-${t.slice(7)}` : t.length === 10 ? `(${t.slice(0, 2)}) ${t.slice(2, 6)}-${t.slice(6)}` : t

/** Moradores da cidade que avisaram "estou seguro" nas últimas 24 h. */
export function SafeReports({ avisos, carregando, erro, onTentarNovamente, cidade }) {
  return (
    <section aria-labelledby="seguros-titulo" className="flex flex-col gap-3">
      <div className="flex items-baseline justify-between gap-3">
        <h2 id="seguros-titulo" className="text-2xl font-extrabold">
          Avisaram que estão seguros{cidade ? ` em ${cidade.nome}` : ''}
        </h2>
        <p className="text-sm font-semibold text-ink2">Últimas 24 h · {carregando ? '…' : avisos.length}</p>
      </div>

      {erro && <ErroApi erro={erro} onTentarNovamente={onTentarNovamente} />}
      {carregando && avisos.length === 0 && <Carregando texto="Buscando avisos…" />}
      {!carregando && !erro && avisos.length === 0 && (
        <p className="rounded-2xl border-2 border-dashed border-line-strong bg-surface p-6 text-base font-semibold text-ink2">
          Ninguém avisou que está seguro nas últimas 24 horas.
        </p>
      )}

      <ul className="grid gap-3 md:grid-cols-2">
        {avisos.map((a) => (
          <li key={a.id} className="flex flex-col gap-1.5 rounded-2xl border-2 border-safe bg-safe-soft p-4 text-ink">
            <p className="flex items-center gap-2 text-lg font-extrabold text-safe-ink">
              <ShieldCheck className="size-5 shrink-0" aria-hidden="true" />
              {a.pessoa}
            </p>
            <p className="text-base">{a.local}</p>
            {a.alertaTipo && <p className="text-sm font-semibold text-ink2">Respondeu ao alerta: {a.alertaTipo}</p>}
            {a.mensagem && <p className="text-base">“{a.mensagem}”</p>}
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
              <p className="text-sm font-semibold text-ink2">Avisou às {a.hora}</p>
              {a.telefone && (
                <a href={`tel:${a.telefone}`} className="flex min-h-11 items-center gap-1.5 text-base font-bold underline underline-offset-4">
                  <Phone className="size-4 shrink-0" aria-hidden="true" />
                  {telefoneFormatado(a.telefone)}
                </a>
              )}
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
