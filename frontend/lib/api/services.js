// Serviços por recurso. Os componentes chamam só estas funções, nunca fetch direto.
// O token do usuário logado vai em todas as chamadas (lib/api/client.js).

import { api } from '@/lib/api/client'
import {
  adaptarAbrigo,
  adaptarAlerta,
  adaptarAreaDetalhe,
  adaptarAreaRisco,
  adaptarOcorrencia,
  adaptarPedido,
  adaptarAvisoSeguro,
  STATUS_PEDIDO_FRONT_PARA_API,
  marcarRecomendado,
} from '@/lib/api/adapters'

// a API exige CPF e telefone só com dígitos
const SEVERIDADE_FRONT_PARA_API = { critico: 'CRITICO', alto: 'ALTO', medio: 'MEDIO', info: 'BAIXO' }

const soDigitos = (v = '') => v.replace(/\D/g, '')

const corpoPerguntas = (perguntas) => perguntas.map(({ pergunta, resposta }) => ({ pergunta: pergunta.trim(), resposta: resposta.trim() }))

function corpoCadastro({ nome, cpf, telefone, email, senha, endereco, perguntas }) {
  return {
    nome: nome.trim(),
    cpf: soDigitos(cpf),
    telefone: soDigitos(telefone),
    email: email.trim(),
    senha,
    ...(endereco && { endereco: corpoEndereco(endereco) }),
    ...(perguntas && { perguntasSeguranca: corpoPerguntas(perguntas) }),
  }
}

const textoOuNulo = (v) => (v && v.trim() ? v.trim() : null)

/**
 * Endereço para a API. modo 'completo' manda CEP e rua (o código IBGE vai junto
 * só como reserva, caso o ViaCEP esteja fora); modo 'cidade' manda só o código IBGE.
 */
export function corpoEndereco({ modo, cep, logradouro, numero, complemento, bairro, codigoIbge, consentimento }) {
  const base = {
    codigoIbge: codigoIbge || null,
    consentimento: Boolean(consentimento),
  }
  if (modo === 'cidade') return base
  return {
    ...base,
    cep: soDigitos(cep),
    logradouro: textoOuNulo(logradouro),
    numero: textoOuNulo(numero),
    complemento: textoOuNulo(complemento),
    bairro: textoOuNulo(bairro),
  }
}

export const authService = {
  /** Devolve { token, usuario }; usuario = { id, nome, email, telefone, perfil, orgaoId, orgaoNome } */
  login({ email, senha }) {
    return api('/api/auth/login', { metodo: 'POST', corpo: { email: email.trim(), senha } })
  },

  /** Login com Google: manda o ID token do Google Identity Services; devolve { token, usuario }. */
  google(idToken) {
    return api('/api/auth/google', { metodo: 'POST', corpo: { idToken } })
  },

  /** Cadastro público: a API sempre cria CIDADAO e já devolve { token, usuario }. */
  cadastrar(dados) {
    return api('/api/auth/cadastro', { metodo: 'POST', corpo: corpoCadastro(dados) })
  },

  // ----- senha esquecida, por perguntas de segurança -----

  /** 1) e-mail -> { perguntas: [3 textos] }. A API nunca diz se o e-mail existe. */
  perguntasRecuperacao(email) {
    return api('/api/auth/recuperacao/perguntas', { metodo: 'POST', corpo: { email: email.trim() } })
  },

  /** 2) respostas -> { tokenRedefinicao, validadeMinutos }. Erradas: 401 com mensagem genérica. */
  conferirRespostas(email, respostas) {
    return api('/api/auth/recuperacao/respostas', { metodo: 'POST', corpo: { email: email.trim(), respostas } })
  },

  /** 3) senha nova (mesmas regras do cadastro). As sessões abertas da conta caem. */
  redefinirSenha(tokenRedefinicao, novaSenha) {
    return api('/api/auth/recuperacao/senha', { metodo: 'POST', corpo: { tokenRedefinicao, novaSenha } })
  },
}

/** Perguntas de segurança do usuário logado (só o texto; as respostas nunca voltam da API). */
export const perguntasSegurancaService = {
  /** { disponivel, configuradas, perguntas }; disponivel = false para conta só do Google */
  buscar({ signal } = {}) {
    return api('/api/usuarios/me/perguntas-seguranca', { signal })
  },

  /** Cadastra ou troca as 3 perguntas; pede a senha atual. */
  salvar(senhaAtual, perguntas) {
    return api('/api/usuarios/me/perguntas-seguranca', {
      metodo: 'PUT',
      corpo: { senhaAtual, perguntas: corpoPerguntas(perguntas) },
    })
  },
}

/** Simulação do simpósio: o participante passa a "estar" no local da simulação (a faculdade). */
export const simulacaoService = {
  /** { ativa, local, latitude, longitude, codigoIbge, cidade, uf }; desligada, só ativa = false */
  configuracao({ signal } = {}) {
    return api('/api/simulacao', { signal })
  },

  /** Entra na simulação; devolve o usuário com modoSimulacao = true. */
  entrar() {
    return api('/api/simulacao/participacao', { metodo: 'PUT' })
  },

  /** Sai da simulação; devolve o usuário com modoSimulacao = false. */
  sair() {
    return api('/api/simulacao/participacao', { metodo: 'DELETE' })
  },
}

export const agentesService = {
  /** Só um agente logado pode chamar; o novo agente entra no órgão de quem cadastrou. */
  cadastrar(dados) {
    return api('/api/agentes', { metodo: 'POST', corpo: corpoCadastro(dados) })
  },
}

export const alertasService = {
  /** @param {{ status?: 'ATIVO'|'ENCERRADO'|'CANCELADO', areaId?: number }} filtros */
  async listar(filtros = {}, { signal } = {}) {
    const dados = await api('/api/alertas', { params: filtros, signal })
    return dados.map(adaptarAlerta)
  },
  /** Agente emite um alerta. O órgão vem do agente logado (token). */
  async emitir({ tipo, severidade, areasIds, instrucao }) {
    const dados = await api('/api/alertas', {
      metodo: 'POST',
      corpo: {
        tipo,
        nivelSeveridade: SEVERIDADE_FRONT_PARA_API[severidade] ?? 'ALTO',
        areasRiscoIds: areasIds,
        instrucao,
      },
    })
    return adaptarAlerta(dados)
  },
  /** Agente encerra um alerta ativo do próprio órgão. */
  async encerrar(id) {
    const dados = await api(`/api/alertas/${id}/status`, { metodo: 'PATCH', corpo: { status: 'ENCERRADO' } })
    return adaptarAlerta(dados)
  },
}

export const areasRiscoService = {
  /** @param {{ localidadeId?: number, nivel?: 'BAIXO'|'MEDIO'|'ALTO', zona?: 'URBANA'|'RURAL' }} filtros */
  async listar(filtros = {}, { signal } = {}) {
    const dados = await api('/api/areas-risco', { params: filtros, signal })
    return dados.map(adaptarAreaRisco)
  },

  async detalhar(id, { signal } = {}) {
    return adaptarAreaDetalhe(await api(`/api/areas-risco/${id}`, { signal }))
  },

  historico(id, { signal } = {}) {
    return api(`/api/areas-risco/${id}/historico`, { signal })
  },

  /**
   * Ocorrências de todas as áreas, já adaptadas.
   * A API só tem histórico por área: faz 1 + N requisições em paralelo.
   * Se o número de áreas crescer, vale criar GET /api/ocorrencias no backend.
   */
  async historicoGeral({ signal } = {}) {
    const areas = await this.listar({}, { signal })
    const listas = await Promise.all(
      areas.map(async (area) => {
        const itens = await this.historico(area.id, { signal })
        return itens.map((o) => adaptarOcorrencia(o, area))
      }),
    )
    return listas.flat()
  },
}

export const abrigosService = {
  /**
   * Abrigos ativos da cidade, do mais perto ao mais longe do centro dela.
   * O primeiro com vaga vem marcado como recomendado.
   */
  async daCidade({ ibge, limite }, { signal } = {}) {
    const dados = await api('/api/abrigos', { params: { ibge, limite }, signal })
    return marcarRecomendado(dados.map(adaptarAbrigo))
  },

  /** Para o agente: situacao 'ATIVO' ou 'CANDIDATO' (escolas, faculdades e ginásios a confirmar). */
  async doAgente({ ibge, situacao, limite = 500 }, { signal } = {}) {
    const dados = await api('/api/abrigos', { params: { ibge, situacao, limite }, signal })
    return dados.map(adaptarAbrigo)
  },

  /** Agente confirma um candidato ou atualiza capacidade, vagas e telefone. */
  async salvarOperacao(id, { capacidade, vagas, telefone }) {
    const dados = await api(`/api/abrigos/${id}/operacao`, {
      metodo: 'PUT',
      corpo: { capacidadeTotal: capacidade, vagasDisponiveis: vagas, telefone: soDigitos(telefone) },
    })
    return adaptarAbrigo(dados)
  },
}

export const localidadesService = {
  listar({ signal } = {}) {
    return api('/api/localidades', { signal })
  },

  /** Só as cidades cobertas pelo SafeZone, com código IBGE e ponto da sede. */
  atendidas({ signal } = {}) {
    return api('/api/localidades', { params: { atendidas: true }, signal })
  },

  /** Desastres já registrados na cidade (Atlas Digital de Desastres): totais, por ano, por tipo e os maiores. */
  historico(ibge, { signal } = {}) {
    return api(`/api/localidades/${ibge}/historico`, { signal })
  },
}

export const cepService = {
  /** { cep, logradouro, bairro, cidade, uf, codigoIbge, atendida }. 404 = CEP não existe. */
  consultar(cep, { signal } = {}) {
    return api(`/api/cep/${soDigitos(cep)}`, { signal })
  },
}

export const enderecoService = {
  /** Endereço do usuário logado, ou null se ele ainda não informou (204). */
  buscar({ signal } = {}) {
    return api('/api/usuarios/me/endereco', { signal })
  },

  salvar(endereco) {
    return api('/api/usuarios/me/endereco', { metodo: 'PUT', corpo: corpoEndereco(endereco) })
  },

  remover() {
    return api('/api/usuarios/me/endereco', { metodo: 'DELETE' })
  },
}

export const eventosClimaticosService = {
  listar({ signal } = {}) {
    return api('/api/eventos-climaticos', { signal })
  },
}

export const previsaoService = {
  /** Previsão de 5 dias do INMET: { cidade, uf, dias: [...], atualizadoEm, desatualizada }. */
  previsao(codigoIbge, { signal } = {}) {
    return api('/api/previsao', { params: { ibge: codigoIbge }, signal })
  },

  /** Avisos do INMET que cobrem a cidade: { avisos: [...], atualizadoEm, desatualizada }. */
  avisos(codigoIbge, { signal } = {}) {
    return api('/api/avisos-meteorologicos', { params: { ibge: codigoIbge }, signal })
  },
}

// próximo passo do atendimento, do ponto de vista do agente
const PROXIMO_STATUS_PEDIDO = { recebido: 'EM_ATENDIMENTO', atendimento: 'CONCLUIDO' }

export const pedidosService = {
  /** Morador abre um pedido (SOS). Sem área ("outro lugar"), a cidade vem do codigoIbge. */
  async abrir({ descricao, areaId, codigoIbge }) {
    const dados = await api('/api/pedidos-ajuda', {
      metodo: 'POST',
      corpo: { descricao, areaRiscoId: areaId ?? null, codigoIbge: codigoIbge ?? null },
    })
    return adaptarPedido(dados)
  },

  /** Pedidos do morador logado, mais recentes primeiro. */
  async meus({ signal } = {}) {
    const dados = await api('/api/pedidos-ajuda/meus', { signal })
    return dados.map(adaptarPedido)
  },

  /** Morador cancela o próprio pedido. */
  async cancelar(id) {
    return adaptarPedido(await api(`/api/pedidos-ajuda/${id}/cancelar`, { metodo: 'PATCH' }))
  },

  /**
   * Depois da conclusão, o morador conta onde está (uma vez só por pedido).
   * situacao: 'ABRIGO' (com abrigoId; ocupa uma vaga), 'LOCAL_SEGURO' ou
   * 'PRECISA_AJUDA' (abre um novo pedido, com a mensagem opcional).
   * Abrigo lotado: a API responde 422 com a mensagem.
   */
  async confirmarChegada(id, { situacao, abrigoId, mensagem }) {
    const dados = await api(`/api/pedidos-ajuda/${id}/chegada`, {
      metodo: 'POST',
      corpo: { situacao, abrigoId: abrigoId ?? null, mensagem: textoOuNulo(mensagem ?? '') },
    })
    return adaptarPedido(dados)
  },

  /**
   * Abrigos ativos e com vaga perto do pedido (ponto do pedido, da área ou centro da cidade).
   * coords { lat, lng } opcional, para quando houver a posição real do morador.
   */
  async abrigosSugeridos(id, { coords, signal } = {}) {
    const params = coords ? { lat: coords.lat, lng: coords.lng } : {}
    const dados = await api(`/api/pedidos-ajuda/${id}/abrigos-sugeridos`, { params, signal })
    return marcarRecomendado(dados.map(adaptarAbrigo))
  },

  /** Morador (ou agente) registra a saída do abrigo: a vaga volta. */
  async registrarSaidaAbrigo(id) {
    return adaptarPedido(await api(`/api/pedidos-ajuda/${id}/saida-abrigo`, { metodo: 'PATCH' }))
  },

  /**
   * Fila do agente. status: 'ativos' (recebido + em atendimento), 'recebido', 'atendimento',
   * 'concluido' ou 'cancelado'. ibge e areaId filtram por cidade e área.
   */
  async fila({ status = 'ativos', ibge, areaId } = {}, { signal } = {}) {
    const params = {
      status: status === 'ativos' ? undefined : STATUS_PEDIDO_FRONT_PARA_API[status],
      ibge,
      areaRiscoId: areaId,
    }
    const dados = await api('/api/pedidos-ajuda', { params, signal })
    return dados.map(adaptarPedido)
  },

  /** Agente avança o atendimento: recebido -> em atendimento -> concluído. */
  async avancar(pedido) {
    const status = PROXIMO_STATUS_PEDIDO[pedido.status]
    if (!status) return pedido
    return adaptarPedido(await api(`/api/pedidos-ajuda/${pedido.id}/status`, { metodo: 'PATCH', corpo: { status } }))
  },
}

export const avisosSeguroService = {
  /** Morador avisa que está seguro. Tudo opcional: mensagem, área, cidade e o alerta respondido. */
  async avisar({ mensagem, areaId, codigoIbge, alertaId } = {}) {
    const dados = await api('/api/avisos-seguro', {
      metodo: 'POST',
      corpo: { mensagem: mensagem || null, areaRiscoId: areaId ?? null, codigoIbge: codigoIbge ?? null, alertaId: alertaId ?? null },
    })
    return adaptarAvisoSeguro(dados)
  },

  /** Aviso ainda válido (últimas 24 h) do morador logado, ou null. */
  async meu({ signal } = {}) {
    const dados = await api('/api/avisos-seguro/meu', { signal })
    return dados ? adaptarAvisoSeguro(dados) : null
  },

  /** Morador desfaz o aviso. */
  desfazer(id) {
    return api(`/api/avisos-seguro/${id}`, { metodo: 'DELETE' })
  },

  /** Agente: avisos da cidade nas últimas horas (padrão 24). */
  async daCidade({ ibge, horas } = {}, { signal } = {}) {
    const dados = await api('/api/avisos-seguro', { params: { ibge, horas }, signal })
    return dados.map(adaptarAvisoSeguro)
  },
}
