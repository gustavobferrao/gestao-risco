'use client'

import { CircleAlert, ShieldQuestion } from 'lucide-react'
import { FloatingField } from '@/components/signup/floating-field'

/**
 * As 3 perguntas de segurança que o próprio usuário escreve (cadastro e Preferências).
 * valores: [{ pergunta, resposta }] x3; erros: [{ pergunta?, resposta? }] x3 (só os que já devem aparecer).
 */
export function CamposPerguntas({ idPrefixo = 'ps', valores, erros = [], erroGeral, onChange, onBlur }) {
  return (
    <div className="flex flex-col gap-4">
      <div className="flex items-start gap-3 rounded-xl bg-brand-soft p-3 text-base">
        <ShieldQuestion className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
        <p>
          Escolha perguntas que <strong>só você sabe responder</strong> e cuja resposta não está nas suas redes
          sociais. Evite nome da mãe, cidade natal ou data de nascimento. Maiúsculas, acentos e pontuação não fazem
          diferença na resposta.
        </p>
      </div>

      {erroGeral && (
        <p role="alert" className="flex items-start gap-2 rounded-xl border-l-4 border-crit bg-crit-soft p-3 text-base font-bold text-crit-ink">
          <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
          {erroGeral}
        </p>
      )}

      {valores.map((item, i) => (
        <fieldset key={i} className="flex flex-col gap-3 rounded-xl border-2 border-line p-3 sm:p-4">
          <legend className="px-1 text-base font-extrabold">{`Pergunta ${i + 1}`}</legend>
          <FloatingField
            id={`${idPrefixo}-pergunta-${i}`}
            label="Sua pergunta"
            autoComplete="off"
            maxLength={150}
            value={item.pergunta}
            error={erros[i]?.pergunta}
            hint={i === 0 ? 'Exemplo: Qual era o apelido do meu primeiro chefe?' : undefined}
            onChange={(e) => onChange(i, 'pergunta', e.target.value)}
            onBlur={() => onBlur?.(i, 'pergunta')}
          />
          <FloatingField
            id={`${idPrefixo}-resposta-${i}`}
            label="Resposta"
            autoComplete="off"
            maxLength={60}
            value={item.resposta}
            error={erros[i]?.resposta}
            onChange={(e) => onChange(i, 'resposta', e.target.value)}
            onBlur={() => onBlur?.(i, 'resposta')}
          />
        </fieldset>
      ))}
    </div>
  )
}
