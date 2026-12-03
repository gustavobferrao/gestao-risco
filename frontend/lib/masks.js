export const onlyDigits = (valor = '') => valor.replace(/\D/g, '')

export function maskCpf(valor) {
  const d = onlyDigits(valor).slice(0, 11)
  return d
    .replace(/^(\d{3})(\d)/, '$1.$2')
    .replace(/^(\d{3})\.(\d{3})(\d)/, '$1.$2.$3')
    .replace(/\.(\d{3})(\d)/, '.$1-$2')
}

export function maskCnpj(valor) {
  const d = onlyDigits(valor).slice(0, 14)
  return d
    .replace(/^(\d{2})(\d)/, '$1.$2')
    .replace(/^(\d{2})\.(\d{3})(\d)/, '$1.$2.$3')
    .replace(/\.(\d{3})(\d)/, '.$1/$2')
    .replace(/(\d{4})(\d)/, '$1-$2')
}

export function maskTelefone(valor) {
  const d = onlyDigits(valor).slice(0, 11)
  if (d.length <= 10) {
    return d.replace(/^(\d{2})(\d)/, '($1) $2').replace(/(\d{4})(\d)/, '$1-$2')
  }
  return d.replace(/^(\d{2})(\d)/, '($1) $2').replace(/(\d{5})(\d)/, '$1-$2')
}

export function maskCep(valor) {
  return onlyDigits(valor).slice(0, 8).replace(/^(\d{5})(\d)/, '$1-$2')
}

export function cpfValido(valor) {
  const d = onlyDigits(valor)
  if (d.length !== 11 || /^(\d)\1+$/.test(d)) return false
  const digito = (base) => {
    const soma = base.split('').reduce((acc, n, i) => acc + Number(n) * (base.length + 1 - i), 0)
    const resto = (soma * 10) % 11
    return resto === 10 ? 0 : resto
  }
  return digito(d.slice(0, 9)) === Number(d[9]) && digito(d.slice(0, 10)) === Number(d[10])
}

export const cnpjValido = (valor) => onlyDigits(valor).length === 14
export const telefoneValido = (valor) => [10, 11].includes(onlyDigits(valor).length)
export const emailValido = (valor) => /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(valor.trim())

export function forcaSenha(senha) {
  let pontos = 0
  if (senha.length >= 8) pontos += 1
  if (senha.length >= 12) pontos += 1
  if (/[a-z]/.test(senha) && /[A-Z]/.test(senha)) pontos += 1
  if (/\d/.test(senha)) pontos += 1
  if (/[^A-Za-z0-9]/.test(senha)) pontos += 1
  const nivel = Math.min(4, Math.max(senha ? 1 : 0, pontos - (senha.length < 8 ? 1 : 0)))
  const rotulos = ['', 'Fraca', 'Razoável', 'Boa', 'Forte']
  return { nivel, rotulo: rotulos[nivel] }
}

// ===================== senha e perguntas de segurança =====================
// Mesmas regras da API (RegrasSenha e PerguntaSegurancaService).

/** Mensagem de erro da senha, ou undefined se ela vale. BCrypt usa até 72 bytes (acento conta 2). */
export function erroSenha(senha) {
  if (senha.length < 8) return 'A senha precisa ter pelo menos 8 caracteres.'
  if (new TextEncoder().encode(senha).length > 72) return 'A senha pode ter no máximo 72 caracteres (acentos contam 2).'
  return undefined
}

/** Igual à API: minúsculas, sem acentos, pontuação vira espaço, sem espaços extras. */
export function normalizarResposta(texto = '') {
  return texto
    .normalize('NFD')
    .replace(/\p{M}+/gu, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
}

export const PERGUNTAS_VAZIAS = [
  { pergunta: '', resposta: '' },
  { pergunta: '', resposta: '' },
  { pergunta: '', resposta: '' },
]

/** Erros das 3 perguntas: { itens: [{ pergunta?, resposta? } x3] } ou {} se tudo certo. */
export function validarPerguntas(perguntas) {
  const itens = perguntas.map(() => ({}))
  const vistasP = new Map()
  const vistasR = new Map()
  perguntas.forEach(({ pergunta, resposta }, i) => {
    const p = pergunta.trim()
    const r = normalizarResposta(resposta)
    if (p.length < 8) itens[i].pergunta = 'Escreva uma pergunta com pelo menos 8 caracteres.'
    else if (p.length > 150) itens[i].pergunta = 'A pergunta pode ter no máximo 150 caracteres.'
    else if (vistasP.has(normalizarResposta(p))) itens[i].pergunta = 'Esta pergunta repete outra. Escreva uma diferente.'
    else vistasP.set(normalizarResposta(p), i)

    if (r.length < 3) itens[i].resposta = 'A resposta precisa ter pelo menos 3 letras ou números.'
    else if (resposta.trim().length > 60) itens[i].resposta = 'A resposta pode ter no máximo 60 caracteres.'
    else if (vistasR.has(r)) itens[i].resposta = 'Esta resposta repete outra. Use respostas diferentes.'
    else if (normalizarResposta(p).includes(r)) itens[i].resposta = 'A resposta não pode aparecer na pergunta.'
    else vistasR.set(r, i)
  })
  return itens.some((e) => Object.keys(e).length > 0) ? { itens } : {}
}
