// Adaptadores: convertem os DTOs da API para o formato que os componentes já usam.
// Mantém as telas desacopladas dos nomes/enums do backend.

import { distanciaKm } from '@/lib/geo'

// Severidade do alerta (API) -> chave de lib/severity.js
export const SEVERIDADE_API_PARA_FRONT = {
  CRITICO: 'critico',
  ALTO: 'alto',
  MEDIO: 'medio',
  BAIXO: 'info',
}

// Inverso, para quando o front enviar severidade à API (emissão de alerta)
export const SEVERIDADE_FRONT_PARA_API = Object.fromEntries(
  Object.entries(SEVERIDADE_API_PARA_FRONT).map(([api, front]) => [front, api]),
)

// Nível de risco da área (API não tem CRITICO)
const NIVEL_RISCO_API_PARA_FRONT = {
  ALTO: 'alto',
  MEDIO: 'medio',
  BAIXO: 'info',
}

const STATUS_ALERTA_API_PARA_FRONT = {
  ATIVO: 'ativo',
  ENCERRADO: 'resolvido',
  CANCELADO: 'cancelado',
}

// A API ainda não tem instrução por alerta: usa um texto padrão por severidade.
const INSTRUCAO_PADRAO = {
  critico: 'Saia agora da área de risco e siga para o abrigo mais próximo.',
  alto: 'Evite a área afetada e fique atento às orientações da Defesa Civil.',
  medio: 'Acompanhe as atualizações e evite deslocamentos desnecessários na área.',
  info: 'Fique atento às atualizações da Defesa Civil.',
}

/** Minutos decorridos desde uma data ISO sem fuso (LocalDateTime do Java = horário local). */
export function minutosDesde(dataIso) {
  if (!dataIso) return 0
  const diff = Date.now() - new Date(dataIso).getTime()
  return Math.max(0, Math.round(diff / 60000))
}

const paraNumero = (v) => (v === null || v === undefined ? null : Number(v))

function coordenadas(latitude, longitude) {
  const lat = paraNumero(latitude)
  const lng = paraNumero(longitude)
  return lat === null || lng === null ? null : { lat, lng }
}

/** AlertaResponse -> alerta do front (lib/mock-data.js#alertas) */
export function adaptarAlerta(a) {
  const nivel = SEVERIDADE_API_PARA_FRONT[a.nivelSeveridade] ?? 'info'
  const areas = a.areas ?? []
  return {
    id: a.id,
    tipo: a.tipo,
    nivel_severidade: nivel,
    status: STATUS_ALERTA_API_PARA_FRONT[a.status] ?? 'ativo',
    local: areas.map((ar) => ar.nome).join(', ') || 'Área não informada',
    // cidade e ponto de cada área: o morador vê só os alertas da cidade dele,
    // e o abrigo recomendado é o mais perto da área do alerta
    areas: areas.map((ar) => ({
      id: ar.id,
      nome: ar.nome,
      codigoIbge: ar.codigoIbge ?? null,
      cidade: ar.cidade ?? null,
      coords: coordenadas(ar.latitude, ar.longitude),
    })),
    fonte: a.orgaoNome,
    orgaoId: a.orgaoId,
    dataEmissao: a.dataEmissao,
    minutosAtras: minutosDesde(a.dataEmissao),
    // instrução escrita pelo agente; alertas antigos (sem instrução) usam a padrão do nível
    instrucao: a.instrucao?.trim() || INSTRUCAO_PADRAO[nivel],
  }
}

/** AreaRiscoResumoResponse -> zona do mapa */
export function adaptarAreaRisco(a) {
  return {
    id: a.id,
    nome: a.nome,
    nivel: NIVEL_RISCO_API_PARA_FRONT[a.nivelRisco] ?? 'info',
    zona: a.zona,
    localidadeId: a.localidadeId,
    localidade: a.localidadeNome,
    alertasAtivos: Number(a.alertasAtivos ?? 0),
    // a API não tem status da área: "ativo" = tem alerta ativo agora
    status: Number(a.alertasAtivos ?? 0) > 0 ? 'ativo' : 'resolvido',
    coords: coordenadas(a.latitude, a.longitude),
  }
}

/** AbrigoProximoResponse -> abrigo do front (lib/mock-data.js#abrigos). distanciaKm parte do centro da cidade. */
export function adaptarAbrigo(a) {
  const distanciaKm = Math.round(Number(a.distanciaKm) * 10) / 10
  return {
    id: a.id,
    nome: a.nome,
    telefone: a.telefone,
    endereco: [a.logradouro, a.bairro].filter(Boolean).join(' — ') || 'Endereço não informado',
    logradouro: a.logradouro,
    bairro: a.bairro,
    cep: a.cep,
    capacidade: a.capacidadeTotal,
    vagas_disponiveis: a.vagasDisponiveis,
    distanciaKm,
    situacao: a.situacao, // 'ATIVO' | 'CANDIDATO'
    tipo: a.tipo, // 'ABRIGO' | 'ESCOLA' | 'FACULDADE' | 'GINASIO'
    fonte: a.fonte,
    coords: coordenadas(a.latitude, a.longitude),
    // a API/banco ainda não têm dados de pets: null = "sem informação"
    aceitaPets: null,
    capacidadePets: null,
    vagasPets: null,
    recomendado: false,
  }
}

const MINUTOS_POR_DIA = 24 * 60

/** HistoricoItemResponse (+ área de onde veio) -> item da linha do tempo do agente */
export function adaptarOcorrencia(o, area) {
  return {
    id: `oc-${o.id}`,
    origem: 'ocorrencia',
    data: o.dataOcorrencia,
    diasAtras: Math.floor(minutosDesde(o.dataOcorrencia) / MINUTOS_POR_DIA),
    categoria: o.classificacao, // Hidrológico, Geológico, Meteorológico, Climatológico
    titulo: o.evento,
    area: area.nome,
    cidade: area.localidade, // nome da cidade da área (filtro por região do agente)
    areas: [{ id: area.id, nome: area.nome }],
    nivel: area.nivel, // a ocorrência não tem nível próprio: usa o da área
  }
}

/** AreaRiscoDetalheResponse -> tela de detalhe da área */
export function adaptarAreaDetalhe(d) {
  return {
    id: d.id,
    nome: d.nome,
    descricao: d.descricao,
    zona: d.zona,
    nivel: NIVEL_RISCO_API_PARA_FRONT[d.nivelRisco] ?? 'info',
    populacaoAfetada: d.populacaoAfetada,
    coords: coordenadas(d.latitude, d.longitude),
    localidade: d.localidade, // { id, nome, populacao, area (km²) }
    enderecos: d.enderecos ?? [],
    alertasAtivos: (d.alertasAtivos ?? []).map(adaptarAlerta),
    historico: (d.historico ?? [])
      .map((h) => ({ id: h.id, evento: h.evento, classificacao: h.classificacao, data: h.dataOcorrencia }))
      .sort((a, b) => new Date(b.data) - new Date(a.data)),
  }
}

/** Alerta já adaptado -> item da linha do tempo do agente */
export function alertaComoHistorico(a) {
  return {
    id: `al-${a.id}`,
    origem: 'alerta',
    data: a.dataEmissao,
    diasAtras: Math.floor(a.minutosAtras / MINUTOS_POR_DIA),
    categoria: 'alerta',
    titulo: `Alerta emitido: ${a.tipo}`,
    area: a.local,
    areas: a.areas ?? [],
    nivel: a.nivel_severidade,
  }
}

const ORDEM_SEVERIDADE = { critico: 0, alto: 1, medio: 2, info: 3 }

/**
 * Área de referência da cidade: a área com ponto do alerta ativo mais grave
 * (e mais recente, no empate). null quando a cidade não tem alerta ativo.
 */
export function areaDoAlertaMaisGrave(alertas, ibge) {
  const ativos = alertas
    .filter((a) => a.status === 'ativo')
    .sort(
      (x, y) =>
        (ORDEM_SEVERIDADE[x.nivel_severidade] ?? 9) - (ORDEM_SEVERIDADE[y.nivel_severidade] ?? 9) ||
        x.minutosAtras - y.minutosAtras,
    )
  for (const alerta of ativos) {
    const area = alerta.areas.find((ar) => ar.codigoIbge === ibge && ar.coords)
    if (area) return area
  }
  return null
}

/**
 * Mede os abrigos a partir de um ponto (a área do alerta), reordena e marca de novo
 * o recomendado. Sem ponto, devolve a lista como veio (medida do centro da cidade).
 */
export function medirAPartirDe(abrigos, area) {
  if (!area?.coords) return abrigos
  const medidos = abrigos
    .filter((a) => a.coords)
    .map((a) => ({
      ...a,
      distanciaKm: Math.round(distanciaKm(area.coords, a.coords) * 10) / 10,
      referencia: area.nome,
      recomendado: false,
    }))
    .sort((x, y) => x.distanciaKm - y.distanciaKm || x.nome.localeCompare(y.nome))
  return marcarRecomendado(medidos)
}

/** Marca como recomendado o abrigo mais próximo que ainda tem vagas. */
export function marcarRecomendado(abrigos) {
  const indice = abrigos.findIndex((a) => a.vagas_disponiveis > 0)
  return abrigos.map((a, i) => (i === indice ? { ...a, recomendado: true } : a))
}

// Status do pedido de ajuda (API) -> chave do front (lib/mock-data.js#etapasChamado)
export const STATUS_PEDIDO_API_PARA_FRONT = {
  ABERTO: 'recebido',
  EM_ATENDIMENTO: 'atendimento',
  CONCLUIDO: 'concluido',
  CANCELADO: 'cancelado',
}
export const STATUS_PEDIDO_FRONT_PARA_API = Object.fromEntries(
  Object.entries(STATUS_PEDIDO_API_PARA_FRONT).map(([api, front]) => [front, api]),
)
const ETAPA_PEDIDO = { recebido: 0, atendimento: 1, concluido: 2, cancelado: -1 }

/** "14:21" se for hoje; "28/11 14:21" se for outro dia. */
export function horaCurta(dataIso) {
  if (!dataIso) return null
  const d = new Date(dataIso)
  const hora = d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
  if (d.toDateString() === new Date().toDateString()) return hora
  return `${d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })} ${hora}`
}

/** PedidoAjudaResponse -> chamado do front (morador) e item da fila (agente) */
export function adaptarPedido(p) {
  const status = STATUS_PEDIDO_API_PARA_FRONT[p.status] ?? 'recebido'
  const localizacao = p.areaRiscoNome
    ? [p.areaRiscoNome, p.cidade].filter(Boolean).join(', ')
    : p.cidade
      ? `Outro lugar em ${p.cidade}`
      : 'Local não informado'
  return {
    id: p.id,
    protocolo: `#${p.id}`,
    status,
    ativo: status === 'recebido' || status === 'atendimento',
    descricao: p.descricao,
    localizacao,
    areaId: p.areaRiscoId,
    areaNome: p.areaRiscoNome,
    codigoIbge: p.codigoIbge,
    cidade: p.cidade,
    solicitante: p.usuarioNome,
    telefone: p.usuarioTelefone,
    dataSolicitacao: p.dataHoraSolicitacao,
    minutosAtras: minutosDesde(p.dataHoraSolicitacao),
    aberto_em: horaCurta(p.dataHoraSolicitacao),
    horario: horaCurta(p.dataHoraSolicitacao),
    etapaAtual: ETAPA_PEDIDO[status],
    // horário de cada etapa: recebido, em atendimento, concluído
    horarios: [
      horaCurta(p.dataHoraSolicitacao),
      horaCurta(p.dataHoraAtendimento),
      status === 'concluido' ? horaCurta(p.dataHoraEncerramento) : null,
    ],
    encerrado_em: horaCurta(p.dataHoraEncerramento),
    // calculado na busca (o pedido do morador é recarregado a cada 20 s)
    minutosDesdeEncerramento: p.dataHoraEncerramento ? minutosDesde(p.dataHoraEncerramento) : null,
    // resposta do morador depois da conclusão: 'ABRIGO' | 'LOCAL_SEGURO' | 'PRECISA_AJUDA' | null (sem resposta)
    chegada: p.situacaoChegada ?? null,
    abrigoChegada: p.abrigoChegadaId ? { id: p.abrigoChegadaId, nome: p.abrigoChegadaNome } : null,
    chegada_em: horaCurta(p.dataHoraChegada),
    saidaAbrigo_em: horaCurta(p.dataHoraSaidaAbrigo),
    noAbrigo: Boolean(p.abrigoChegadaId && !p.dataHoraSaidaAbrigo),
    // falta o morador dizer onde está (só depois da conclusão)
    aguardandoChegada: status === 'concluido' && !p.situacaoChegada,
    pedidoOrigemId: p.pedidoOrigemId ?? null,
  }
}

/** AvisoSeguroResponse -> aviso de "estou seguro" do front */
export function adaptarAvisoSeguro(a) {
  return {
    id: a.id,
    mensagem: a.mensagem,
    pessoa: a.usuarioNome,
    telefone: a.usuarioTelefone,
    areaId: a.areaRiscoId,
    local: a.areaRiscoNome
      ? [a.areaRiscoNome, a.cidade].filter(Boolean).join(', ')
      : a.cidade
        ? `Outro lugar em ${a.cidade}`
        : 'Local não informado',
    alertaId: a.alertaId,
    alertaTipo: a.alertaTipo,
    data: a.dataHora,
    hora: horaCurta(a.dataHora),
    minutosAtras: minutosDesde(a.dataHora),
  }
}
