'use client'

import { CamposPerguntas } from '@/components/seguranca/campos-perguntas'

/** Passo das perguntas de segurança: são o jeito de recuperar a senha esquecida. */
export function StepSecurity({ form }) {
  return (
    <div className="flex flex-col gap-4">
      <div>
        <h2 className="text-2xl font-extrabold">Perguntas de segurança</h2>
        <p className="mt-1 text-base text-ink2">
          Se você esquecer a senha, vai responder estas 3 perguntas para criar uma nova. Escreva as suas.
        </p>
      </div>
      <CamposPerguntas
        idPrefixo="cadastro"
        valores={form.dados.perguntas}
        erros={form.errosPerguntas}
        erroGeral={form.erroPerguntasGeral}
        onChange={form.setPergunta}
        onBlur={form.tocarPergunta}
      />
    </div>
  )
}
