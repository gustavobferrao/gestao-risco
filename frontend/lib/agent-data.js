import { CloudLightning, CloudRain, Ellipsis, Mountain, Thermometer } from 'lucide-react'

export const orgao = 'Defesa Civil SP'

export const agente = {
  nome: 'Carla Menezes',
  iniciais: 'CM',
  email: 'carla.menezes@defesacivil.sp.gov.br',
}

// Tipos de evento do alerta, agrupados como o catálogo evento_climatico do banco
// (hidrológico, geológico, meteorológico, climatológico). O rótulo é o que vai
// para a API (AlertaRequest.tipo) e aparece para o morador.
export const categoriasEvento = [
  {
    id: 'agua',
    label: 'Chuva e água',
    Icon: CloudRain,
    tipos: [
      { id: 'chuva-forte', label: 'Chuva forte' },
      { id: 'alagamento', label: 'Alagamento' },
      { id: 'enchente', label: 'Enchente' },
      { id: 'ressaca', label: 'Ressaca e maré alta' },
    ],
  },
  {
    id: 'terra',
    label: 'Movimento de terra',
    Icon: Mountain,
    tipos: [
      { id: 'deslizamento', label: 'Deslizamento' },
      { id: 'desabamento', label: 'Desabamento' },
      { id: 'erosao', label: 'Erosão' },
    ],
  },
  {
    id: 'tempestade',
    label: 'Tempestade e vento',
    Icon: CloudLightning,
    tipos: [
      { id: 'tempestade', label: 'Tempestade' },
      { id: 'vendaval', label: 'Vendaval' },
      { id: 'granizo', label: 'Granizo' },
    ],
  },
  {
    id: 'temperatura',
    label: 'Calor, frio e seca',
    Icon: Thermometer,
    tipos: [
      { id: 'onda-calor', label: 'Onda de calor' },
      { id: 'onda-frio', label: 'Onda de frio' },
      { id: 'estiagem', label: 'Estiagem e seca' },
    ],
  },
  { id: 'outro', label: 'Outro', Icon: Ellipsis, tipos: [{ id: 'outros', label: 'Outro' }] },
]

/** Todos os tipos, cada um com a categoria dele. */
export const tiposEvento = categoriasEvento.flatMap((c) => c.tipos.map((t) => ({ ...t, categoria: c.id })))

export const niveisSeveridade = ['critico', 'alto', 'medio', 'info']

export const statusPedido = [
  { id: 'recebido', label: 'Recebido', proxima: 'Iniciar atendimento' },
  { id: 'atendimento', label: 'Em atendimento', proxima: 'Concluir' },
  { id: 'concluido', label: 'Concluído', proxima: null },
  { id: 'cancelado', label: 'Cancelado', proxima: null },
]

