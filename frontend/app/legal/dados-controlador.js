/**
 * Dados de quem responde pelo SafeZone, usados na Política de privacidade e nos Termos de uso.
 *
 * PREENCHER ANTES DE PUBLICAR: tudo que está entre colchetes é marcador e aparece
 * destacado em amarelo nas páginas até ser trocado pelo dado real.
 */
export const CONTROLADOR = {
  nome: '[RAZÃO SOCIAL DO CONTROLADOR]',
  cnpj: '[CNPJ]',
  endereco: '[ENDEREÇO COMPLETO DO CONTROLADOR]',
  encarregadoNome: '[NOME DO ENCARREGADO PELO TRATAMENTO DE DADOS (DPO)]',
  encarregadoEmail: '[E-MAIL DO ENCARREGADO]',
  foro: '[CIDADE/UF DO FORO]',
}

/** Prazo de guarda dos pedidos de ajuda e avisos depois de encerrados. */
export const PRAZO_GUARDA_OCORRENCIAS = '[PRAZO, por exemplo 5 anos]'

/** Região onde ficam o banco de dados (TiDB Cloud) e a API (Render). */
export const REGIAO_SERVIDORES = '[REGIÃO DOS SERVIDORES, por exemplo Estados Unidos]'

export const VERSAO_DOCUMENTOS = '2026-12'
export const VIGENCIA_DOCUMENTOS = '3 de dezembro de 2026'

/** true quando o texto ainda é um marcador a preencher. */
export const ehMarcador = (texto) => typeof texto === 'string' && texto.startsWith('[')
