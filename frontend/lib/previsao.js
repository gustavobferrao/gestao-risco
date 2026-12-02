// Apoio da aba "Previsão do tempo" (dados do INMET vindos da API).
// Datas e horários dos avisos já vêm no horário de Brasília: não converter fuso.

const FUSO = 'America/Sao_Paulo'
const ORDEM_NIVEL = ['critico', 'alto', 'medio', 'info']

/** "2026-11-29" de hoje em Brasília. */
export function hojeEmBrasilia() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: FUSO }).format(new Date())
}

/** "2026-11-29" -> "29/11" */
export function diaMes(data) {
  const [, m, d] = data.split('-')
  return `${d}/${m}`
}

/** "2026-11-29T09:05:00" -> { data: "2026-11-29", texto: "29/11 às 09:05" } */
export function dataHoraAviso(valor) {
  const [data, hora = ''] = valor.split('T')
  return { data, texto: `${diaMes(data)} às ${hora.slice(0, 5)}` }
}

/** Instante da API (ISO com Z) -> "14:05" em Brasília. */
export function horaBrasilia(instante) {
  if (!instante) return ''
  return new Date(instante).toLocaleTimeString('pt-BR', { timeZone: FUSO, hour: '2-digit', minute: '2-digit' })
}

export function rotuloDia(dia, hoje) {
  if (dia.data === hoje) return 'Hoje'
  const amanha = new Date(`${hoje}T12:00:00Z`)
  amanha.setUTCDate(amanha.getUTCDate() + 1)
  if (dia.data === amanha.toISOString().slice(0, 10)) return 'Amanhã'
  return dia.diaSemana?.replace('-Feira', '') ?? diaMes(dia.data)
}

/** Do mais grave para o mais leve (estável: empate mantém a ordem de início). */
export function porGravidade(avisos) {
  return [...avisos].sort((a, b) => ORDEM_NIVEL.indexOf(a.nivel) - ORDEM_NIVEL.indexOf(b.nivel))
}

export function maisGrave(avisos) {
  return porGravidade(avisos)[0] ?? null
}

/** Avisos cujo período toca o dia ("2026-11-29"). */
export function avisosDoDia(avisos, data) {
  return avisos.filter((a) => a.inicio.slice(0, 10) <= data && data <= a.fim.slice(0, 10))
}

const CHUVOSO = ['tempestade', 'chuva-forte', 'chuva']

/**
 * "O que isso significa": texto montado por regras a partir dos avisos e da previsão, sem IA.
 * Devolve uma lista de parágrafos.
 */
export function oQueSignifica({ cidade, avisos, dias, agente, hoje }) {
  const emVigor = avisos.filter((a) => a.emVigor)
  const proximos = avisos.filter((a) => !a.emVigor)
  const grave = maisGrave(emVigor)
  const textos = []

  if (grave) {
    const fim = dataHoraAviso(grave.fim).texto
    textos.push(
      `O INMET emitiu aviso de ${grave.descricao.toLowerCase()} (${grave.severidade}) para ${cidade} até ${fim}.` +
        (grave.riscos?.[0] ? ` ${grave.riscos[0]}` : ''),
    )
    if (grave.nivel === 'alto' || grave.nivel === 'critico')
      textos.push(
        agente
          ? 'Recomenda-se emitir um alerta preventivo para as áreas de risco da cidade e conferir a capacidade dos abrigos.'
          : 'Se você mora em encosta ou perto de rio, fique atento a rachaduras, barulho de terra ou água subindo, deixe documentos e remédios à mão e saiba qual é o abrigo mais próximo.',
      )
    else textos.push('É um aviso de atenção: acompanhe a previsão e evite áreas que costumam alagar se a chuva apertar.')
  } else if (proximos.length > 0) {
    const p = maisGrave(proximos)
    textos.push(
      `Não há aviso em vigor agora, mas o INMET já prevê ${p.descricao.toLowerCase()} (${p.severidade}) a partir de ${dataHoraAviso(p.inicio).texto}.`,
    )
  } else {
    textos.push(`Não há avisos do INMET para ${cidade} nos próximos dias.`)
  }

  const chuvosos = dias.filter((d) => CHUVOSO.includes(d.condicao))
  if (chuvosos.length > 0) {
    const nomes = chuvosos.map((d) => rotuloDia(d, hoje).toLowerCase())
    const lista = nomes.length > 1 ? `${nomes.slice(0, -1).join(', ')} e ${nomes.at(-1)}` : nomes[0]
    textos.push(`A previsão indica chuva ${chuvosos.length > 1 ? 'nos dias' : 'em'}: ${lista}.`)
  } else if (dias.length > 0) {
    textos.push('A previsão não indica chuva nos próximos dias.')
  }
  return textos
}

/** Aviso do INMET -> dados iniciais do modal "Emitir alerta" do agente. */
export function alertaPreventivoDoAviso(aviso, cidade) {
  const d = aviso.descricao.toLowerCase()
  // tipo de lib/agent-data.js#categoriasEvento mais próximo da descrição do INMET
  let tipo = 'outros'
  if (/tempestade|raio/.test(d)) tipo = 'tempestade'
  else if (/granizo/.test(d)) tipo = 'granizo'
  else if (/vento|vendaval|ciclone/.test(d)) tipo = 'vendaval'
  else if (/chuv|acumulado/.test(d)) tipo = 'chuva-forte'
  else if (/calor/.test(d)) tipo = 'onda-calor'
  else if (/frio|geada/.test(d)) tipo = 'onda-frio'
  else if (/seca|estiagem|umidade/.test(d)) tipo = 'estiagem'
  else if (/ressaca|ondas|mar[eé]/.test(d)) tipo = 'ressaca'
  const periodo = `de ${dataHoraAviso(aviso.inicio).texto} até ${dataHoraAviso(aviso.fim).texto}`
  const instrucoes = (aviso.instrucoes ?? []).slice(0, 3).join(' ')
  return {
    area: cidade,
    tipo,
    severidade: aviso.nivel === 'info' ? 'medio' : aviso.nivel,
    instrucao: `Aviso do INMET: ${aviso.descricao} (${aviso.severidade}) em ${cidade}, ${periodo}. ${instrucoes}`.trim(),
  }
}
