import { ehMarcador } from './dados-controlador'

/** Mostra um dado do controlador; se ainda for marcador, destaca para ninguém esquecer de preencher. */
export function Dado({ children }) {
  if (!ehMarcador(children)) return children
  return <mark className="rounded bg-yellow-200 px-1 font-bold text-black">{children}</mark>
}

export function Secao({ id, titulo, children }) {
  return (
    <section aria-labelledby={id} className="scroll-mt-6">
      <h2 id={id} className="text-xl font-extrabold sm:text-2xl">
        {titulo}
      </h2>
      <div className="mt-3 flex flex-col gap-3 text-base leading-relaxed">{children}</div>
    </section>
  )
}

export function Lista({ itens }) {
  return (
    <ul className="flex list-disc flex-col gap-2 pl-6">
      {itens.map((item, i) => (
        <li key={i}>{item}</li>
      ))}
    </ul>
  )
}

/** Índice com links para as seções da página. */
export function Indice({ secoes }) {
  return (
    <nav aria-label="Nesta página" className="rounded-2xl border-2 border-line bg-surface p-4">
      <p className="text-sm font-bold uppercase tracking-wide text-ink2">Nesta página</p>
      <ol className="mt-2 flex list-decimal flex-col gap-1 pl-6">
        {secoes.map(([id, titulo]) => (
          <li key={id}>
            <a href={`#${id}`} className="font-semibold underline underline-offset-2">
              {titulo}
            </a>
          </li>
        ))}
      </ol>
    </nav>
  )
}
