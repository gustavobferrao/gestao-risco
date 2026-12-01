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
  { id: 'cancelado', label: 'Cancelado', proxima: null },
]

