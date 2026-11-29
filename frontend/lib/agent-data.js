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

