export const orgao = 'Defesa Civil SP'

export const agente = {
  nome: 'Carla Menezes',
  iniciais: 'CM',
  email: 'carla.menezes@defesacivil.sp.gov.br',
}

export const tiposEvento = [
  { id: 'deslizamento', label: 'Deslizamento' },
  { id: 'alagamento', label: 'Alagamento' },
  { id: 'vendaval', label: 'Vendaval' },
  { id: 'outros', label: 'Outro' },
]

export const niveisSeveridade = ['critico', 'alto', 'medio', 'info']

export const statusPedido = [
  { id: 'recebido', label: 'Recebido', proxima: 'Iniciar atendimento' },
  { id: 'atendimento', label: 'Em atendimento', proxima: 'Concluir' },
  { id: 'concluido', label: 'Concluído', proxima: null },
]

export const pedidosIniciais = [
  {
    protocolo: '#8971',
    solicitante: 'Maria Aparecida Lima',
    localizacao: 'Rua do Rio, 88 — Marginal Tietê',
    horario: '14:48',
    minutosAtras: 6,
    status: 'recebido',
  },
  {
    protocolo: '#8969',
    solicitante: 'João Pedro Santos',
    localizacao: 'Avenida Brasil, 1500 — Zona Leste',
    horario: '14:41',
    minutosAtras: 13,
    status: 'recebido',
  },
  {
    protocolo: '#8965',
    solicitante: 'Fernanda Oliveira',
    localizacao: 'Rua Santa Clara, 310 — Parque Leste',
    horario: '14:30',
    minutosAtras: 24,
    status: 'atendimento',
  },
  {
    protocolo: '#8962',
    solicitante: 'Ryan Silva',
    localizacao: 'Rua das Acácias, 120 — Morro da Esperança',
    horario: '14:21',
    minutosAtras: 33,
    status: 'atendimento',
  },
  {
    protocolo: '#8958',
    solicitante: 'Carlos Eduardo Souza',
    localizacao: 'Alameda dos Ipês, 72 — Zona Sul',
    horario: '13:55',
    minutosAtras: 59,
    status: 'concluido',
  },
  {
    protocolo: '#8954',
    solicitante: 'Luzia Ferreira',
    localizacao: 'Rua das Palmeiras, 45 — Vila Nova',
    horario: '13:20',
    minutosAtras: 94,
    status: 'concluido',
  },
]

export const abrigosAgenteIniciais = [
  {
    id: 'sh-1',
    nome: 'E.E. Maria Montessori',
    endereco: 'Rua das Palmeiras, 200 — Vila Nova',
    capacidade: 120,
    vagas: 84,
    telefone: '(11) 3333-1201',
    aceitaPets: true,
    capacidadePets: 15,
    vagasPets: 8,
    coords: { lat: -23.5329, lng: -46.6395 },
  },
  {
    id: 'sh-2',
    nome: 'Ginásio Municipal Vila Nova',
    endereco: 'Avenida dos Esportes, 1000 — Vila Nova',
    capacidade: 300,
    vagas: 210,
    telefone: '(11) 3333-1202',
    aceitaPets: false,
    capacidadePets: 0,
    vagasPets: 0,
    coords: { lat: -23.5412, lng: -46.6521 },
  },
  {
    id: 'sh-3',
    nome: 'CEU Parque Leste',
    endereco: 'Rua Santa Clara, 500 — Parque Leste',
    capacidade: 200,
    vagas: 120,
    telefone: '(11) 3333-1203',
    aceitaPets: true,
    capacidadePets: 20,
    vagasPets: 3,
    coords: { lat: -23.5489, lng: -46.4731 },
  },
  {
    id: 'sh-4',
    nome: 'Salão Paroquial São José',
    endereco: 'Rua do Rio, 15 — Marginal Tietê',
    capacidade: 50,
    vagas: 6,
    telefone: '(11) 3333-1204',
    aceitaPets: false,
    capacidadePets: 0,
    vagasPets: 0,
    coords: { lat: -23.5106, lng: -46.6250 },
  },
]
