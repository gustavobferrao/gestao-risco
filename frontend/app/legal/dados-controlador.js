/**
 * Dados de quem responde pelo SafeZone, usados na Política de privacidade e nos Termos de uso.
 *
 * Um valor entre colchetes é tratado como marcador a preencher e aparece
 * destacado em amarelo nas páginas.
 */
export const CONTROLADOR = {
  nome: 'SafeZone, projeto acadêmico',
  endereco: 'Rua Ipanema, 67, CEP 03164-200, São Paulo/SP',
  encarregadoNome: 'Gustavo Ferrão, Ryan Avellar e Julia Marques',
  encarregadoEmail: 'gustavobferrao@gmail.com',
  foro: 'São Paulo/SP',
}

/** Prazo de guarda dos pedidos de ajuda e avisos depois de encerrados. */
export const PRAZO_GUARDA_OCORRENCIAS = '1 ano'

/** Região onde ficam o banco de dados (TiDB Cloud) e a API (Render). */
export const REGIAO_SERVIDORES = 'Virgínia, Estados Unidos'

export const VERSAO_DOCUMENTOS = '2026-12'
export const VIGENCIA_DOCUMENTOS = '3 de dezembro de 2026'

/** true quando o texto ainda é um marcador a preencher. */
export const ehMarcador = (texto) => typeof texto === 'string' && texto.startsWith('[')
