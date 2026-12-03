import Link from 'next/link'
import { Dado, Indice, Lista, Secao } from '../componentes'
import {
  CONTROLADOR,
  PRAZO_GUARDA_OCORRENCIAS,
  REGIAO_SERVIDORES,
  VERSAO_DOCUMENTOS,
  VIGENCIA_DOCUMENTOS,
} from '../dados-controlador'

export const metadata = {
  title: 'Política de privacidade — SafeZone',
  description: 'Como o SafeZone coleta, usa, guarda e protege os seus dados pessoais, de acordo com a LGPD.',
}

const SECOES = [
  ['quem-somos', 'Quem cuida dos seus dados'],
  ['dados', 'Quais dados coletamos e para quê'],
  ['localizacao', 'Localização'],
  ['navegador', 'O que fica guardado no seu navegador'],
  ['compartilhamento', 'Com quem compartilhamos'],
  ['internacional', 'Transferência para fora do Brasil'],
  ['seguranca', 'Como protegemos os dados'],
  ['retencao', 'Por quanto tempo guardamos'],
  ['direitos', 'Seus direitos'],
  ['menores', 'Crianças e adolescentes'],
  ['mudancas', 'Mudanças nesta política'],
  ['contato', 'Contato'],
]

/** Linhas da tabela de dados: [dados, quando coletamos, para quê, base legal na LGPD]. */
const DADOS = [
  [
    'Nome, CPF, telefone e e-mail',
    'No cadastro',
    'Criar e identificar sua conta, evitar contas duplicadas e permitir que a Defesa Civil fale com você quando você pede ajuda.',
    'Execução do serviço que você contratou (art. 7º, V)',
  ],
  [
    'Senha',
    'No cadastro e na troca de senha',
    'Entrar na conta. Guardamos só um resumo criptográfico (hash bcrypt); ninguém, nem a equipe do SafeZone, consegue ler a senha.',
    'Execução do serviço (art. 7º, V)',
  ],
  [
    'Identificador da conta Google, e-mail e nome',
    'Quando você entra com o Google',
    'Entrar sem criar senha. Não recebemos sua senha do Google nem acesso a outros dados da sua conta Google.',
    'Execução do serviço (art. 7º, V)',
  ],
  [
    'Perguntas de segurança e respostas',
    'No cadastro e em Preferências',
    'Recuperar o acesso se você esquecer a senha. As respostas são guardadas só como resumo criptográfico (hash), do mesmo jeito que a senha; apenas o texto das perguntas fica legível.',
    'Execução do serviço e legítimo interesse em proteger sua conta (art. 7º, V e IX)',
  ],
  [
    'Endereço (CEP, rua, número, complemento, bairro, cidade) ou só a cidade',
    'No cadastro ou em Preferências, se você quiser informar',
    'Avisar sobre riscos perto de você e indicar os abrigos mais próximos.',
    'Seu consentimento (art. 7º, I). Sem a sua autorização o endereço não é salvo.',
  ],
  [
    'Registro do consentimento (finalidade, versão do termo, data do aceite e da revogação)',
    'Quando você autoriza ou apaga o endereço',
    'Comprovar que você autorizou e quando retirou a autorização.',
    'Cumprimento de obrigação legal (art. 7º, II, e art. 8º, § 2º)',
  ],
  [
    'Pedidos de ajuda: descrição, área de risco ou cidade, coordenadas quando enviadas, datas e situação do atendimento',
    'Quando você pede ajuda',
    'Fazer o pedido chegar à Defesa Civil e acompanhar o atendimento.',
    'Proteção da vida e da integridade física (art. 7º, VII, e art. 11, II, "e", se houver dado de saúde)',
  ],
  [
    'Avisos de "estou seguro": mensagem opcional, área ou cidade, alerta respondido e data',
    'Quando você avisa que está seguro',
    'Informar a Defesa Civil para que ela concentre o atendimento em quem ainda precisa.',
    'Proteção da vida e da integridade física (art. 7º, VII)',
  ],
  [
    'Dados de agentes: nome, e-mail, telefone e órgão',
    'Quando um agente é cadastrado por outro agente do mesmo órgão',
    'Dar acesso ao painel da Defesa Civil e registrar quem emitiu alertas e atendeu pedidos.',
    'Execução de políticas públicas e do serviço (art. 7º, III e V)',
  ],
  [
    'Endereço IP e dados técnicos da requisição',
    'Em cada acesso',
    'Limitar tentativas de login e cadastro e bloquear abusos. O controle de tentativas fica só na memória do servidor; os provedores de hospedagem também mantêm registros de acesso.',
    'Legítimo interesse em manter o serviço seguro (art. 7º, IX) e Marco Civil da Internet (art. 15)',
  ],
]

const tdClasse = 'border-t-2 border-line p-3 align-top'

export default function PoliticaPrivacidadePage() {
  return (
    <>
      <div>
        <h1 className="text-3xl font-extrabold sm:text-4xl">Política de privacidade</h1>
        <p className="mt-2 text-base text-ink2">
          Versão {VERSAO_DOCUMENTOS}, em vigor desde {VIGENCIA_DOCUMENTOS}.
        </p>
        <p className="mt-4 text-lg leading-relaxed">
          O SafeZone ajuda moradores a se proteger de enchentes, alagamentos e deslizamentos e ajuda a Defesa Civil a
          avisar e atender quem está em risco. Para isso precisamos de alguns dados seus. Esta política explica, em
          linguagem simples, quais dados são, para que servem, com quem são compartilhados e como você controla tudo
          isso, conforme a Lei Geral de Proteção de Dados (Lei nº 13.709/2018, a LGPD).
        </p>
      </div>

      <Indice secoes={SECOES} />

      <Secao id="quem-somos" titulo="1. Quem cuida dos seus dados">
        <p>
          O controlador dos dados, quem decide como eles são tratados, é <Dado>{CONTROLADOR.nome}</Dado>, CNPJ{' '}
          <Dado>{CONTROLADOR.cnpj}</Dado>, com sede em <Dado>{CONTROLADOR.endereco}</Dado>.
        </p>
        <p>
          O encarregado pelo tratamento de dados pessoais (DPO) é <Dado>{CONTROLADOR.encarregadoNome}</Dado>, que
          atende pelo e-mail <Dado>{CONTROLADOR.encarregadoEmail}</Dado>.
        </p>
        <p>
          Quando um órgão público, como a Defesa Civil do seu município, usa o SafeZone para atender a população, ele
          também trata os dados dos pedidos de ajuda e dos avisos da sua cidade, dentro das competências dele.
        </p>
      </Secao>

      <Secao id="dados" titulo="2. Quais dados coletamos e para quê">
        <p>Coletamos apenas o necessário para o SafeZone funcionar. Não vendemos dados e não usamos seus dados para publicidade.</p>
        <div className="overflow-x-auto rounded-2xl border-2 border-line bg-surface">
          <table className="w-full min-w-[40rem] border-collapse text-left text-sm sm:text-base">
            <caption className="sr-only">Dados pessoais coletados pelo SafeZone</caption>
            <thead>
              <tr className="bg-brand-soft">
                <th scope="col" className="p-3 font-extrabold">Dado</th>
                <th scope="col" className="p-3 font-extrabold">Quando</th>
                <th scope="col" className="p-3 font-extrabold">Para quê</th>
                <th scope="col" className="p-3 font-extrabold">Base legal</th>
              </tr>
            </thead>
            <tbody>
              {DADOS.map(([dado, quando, finalidade, base]) => (
                <tr key={dado}>
                  <th scope="row" className={`${tdClasse} font-bold`}>{dado}</th>
                  <td className={tdClasse}>{quando}</td>
                  <td className={tdClasse}>{finalidade}</td>
                  <td className={tdClasse}>{base}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p>
          <strong>Sobre o texto dos pedidos de ajuda:</strong> escreva só o que a equipe precisa saber para te
          atender (por exemplo, quantas pessoas estão no local, se há feridos, crianças, idosos ou animais de
          estimação). Se você informar algo sobre a saúde de alguém, esse dado é sensível e será usado apenas para o
          atendimento.
        </p>
      </Secao>

      <Secao id="localizacao" titulo="3. Localização">
        <p>
          O SafeZone <strong>não pede nem rastreia a localização GPS do seu aparelho</strong>. As distâncias até os
          abrigos são calculadas a partir do centro da cidade do seu endereço ou da cidade que você escolher na tela.
        </p>
        <p>
          Quando você informa um endereço, guardamos o endereço e, se existirem, as coordenadas do ponto. Em um pedido
          de ajuda, a área de risco, a cidade e, se enviadas, as coordenadas vão junto para que a equipe saiba onde
          você está.
        </p>
      </Secao>

      <Secao id="navegador" titulo="4. O que fica guardado no seu navegador">
        <p>O SafeZone não usa cookies de publicidade nem ferramentas de rastreamento. Guardamos no armazenamento local do navegador apenas:</p>
        <Lista
          itens={[
            'a sua sessão (um token que expira em 12 horas e é apagado quando você sai da conta);',
            'a cidade que você escolheu na tela, quando não há endereço cadastrado;',
            'os alertas que você já dispensou, para não mostrá-los de novo;',
            'para agentes, a cidade escolhida no painel.',
          ]}
        />
        <p>Você pode apagar esses dados a qualquer momento limpando os dados do site no seu navegador.</p>
      </Secao>

      <Secao id="compartilhamento" titulo="5. Com quem compartilhamos">
        <Lista
          itens={[
            <>
              <strong>Agentes da Defesa Civil e de órgãos responsáveis cadastrados no SafeZone:</strong> veem seu nome, telefone, a descrição e
              o local dos seus pedidos de ajuda e avisos de &quot;estou seguro&quot;, para poder atender você.
            </>,
            <>
              <strong>Provedores de infraestrutura</strong>, que guardam e processam os dados em nosso nome e seguindo
              nossas instruções: Vercel (site), Render (servidor da aplicação) e TiDB Cloud, da PingCAP (banco de dados).
            </>,
            <>
              <strong>Google:</strong> só se você escolher entrar com o Google. O Google nos confirma quem você é; as
              regras do Google estão na{' '}
              <a href="https://policies.google.com/privacy?hl=pt-BR" target="_blank" rel="noreferrer" className="font-semibold underline underline-offset-2">
                política de privacidade do Google
              </a>
              .
            </>,
            <>
              <strong>ViaCEP:</strong> recebe apenas o CEP digitado, para preencher rua, bairro e cidade.
            </>,
            <>
              <strong>Mapas (OpenStreetMap) e Google Maps:</strong> ao abrir o mapa, seu navegador baixa as imagens do
              OpenStreetMap, que recebe o seu IP. Ao tocar em &quot;rota&quot;, o Google Maps abre com o destino escolhido.
            </>,
            <>
              <strong>Autoridades públicas:</strong> quando a lei ou uma ordem judicial exigir.
            </>,
          ]}
        />
        <p>As previsões do tempo vêm do INMET; nenhum dado pessoal seu é enviado para ele.</p>
      </Secao>

      <Secao id="internacional" titulo="6. Transferência para fora do Brasil">
        <p>
          Alguns provedores de infraestrutura guardam os dados em servidores fora do Brasil (
          <Dado>{REGIAO_SERVIDORES}</Dado>). Nesses casos a transferência segue o art. 33 da LGPD, com provedores que
          adotam garantias de proteção de dados compatíveis com a lei brasileira, como cláusulas contratuais.
        </p>
      </Secao>

      <Secao id="seguranca" titulo="7. Como protegemos os dados">
        <Lista
          itens={[
            'toda a comunicação é feita por conexão criptografada (HTTPS);',
            'senhas e respostas das perguntas de segurança são guardadas só como resumo criptográfico (hash), nunca em texto legível;',
            'a sessão expira em 12 horas, e trocar a senha encerra as sessões abertas em outros aparelhos;',
            'há limite de tentativas no login, no cadastro e na recuperação de senha, para dificultar ataques;',
            'cada perfil só vê o que precisa: o morador vê apenas os próprios pedidos e avisos; só agentes da Defesa Civil veem os pedidos de outras pessoas;',
            'a recuperação de senha não revela se um e-mail tem ou não conta no SafeZone.',
          ]}
        />
        <p>
          Nenhum sistema é 100% seguro. Se acontecer um incidente que possa trazer risco ou dano relevante a você,
          avisaremos você e a Autoridade Nacional de Proteção de Dados (ANPD), como manda o art. 48 da LGPD.
        </p>
      </Secao>

      <Secao id="retencao" titulo="8. Por quanto tempo guardamos">
        <Lista
          itens={[
            'dados da conta: enquanto a conta existir;',
            'endereço: até você apagá-lo em Preferências ou excluir a conta;',
            <>
              pedidos de ajuda e avisos de &quot;estou seguro&quot;: por <Dado>{PRAZO_GUARDA_OCORRENCIAS}</Dado> depois de
              encerrados, para o histórico de ocorrências da cidade e para prestação de contas dos órgãos públicos;
              depois disso são apagados ou anonimizados;
            </>,
            'registros de acesso: por 6 meses, como exige o Marco Civil da Internet;',
            'registro de consentimento: pelo tempo necessário para comprovar o aceite e a revogação.',
          ]}
        />
        <p>
          Ao excluir a conta, apagamos ou anonimizamos seus dados, exceto o que a lei nos obrigue a manter (art. 16
          da LGPD).
        </p>
      </Secao>

      <Secao id="direitos" titulo="9. Seus direitos">
        <p>Pela LGPD (art. 18), você pode, a qualquer momento e sem custo:</p>
        <Lista
          itens={[
            'confirmar se tratamos seus dados e ter acesso a eles;',
            'corrigir dados incompletos, errados ou desatualizados;',
            'pedir anonimização, bloqueio ou eliminação de dados desnecessários ou tratados em desacordo com a lei;',
            'pedir a portabilidade dos dados para outro serviço;',
            'pedir a eliminação dos dados tratados com base no seu consentimento;',
            'saber com quem compartilhamos seus dados;',
            'retirar o consentimento e saber o que acontece se você não der o consentimento;',
            'pedir revisão de decisões tomadas só por meio automatizado.',
          ]}
        />
        <p>
          Algumas coisas você faz direto no app, em <strong>Preferências</strong>: ver, trocar ou apagar seu endereço
          (o que retira o consentimento) e trocar as perguntas de segurança. Para os demais pedidos, inclusive excluir a
          conta, escreva para <Dado>{CONTROLADOR.encarregadoEmail}</Dado>. Responderemos em até 15 dias.
        </p>
        <p>
          Se não ficar satisfeito com a resposta, você pode reclamar na{' '}
          <a href="https://www.gov.br/anpd" target="_blank" rel="noreferrer" className="font-semibold underline underline-offset-2">
            Autoridade Nacional de Proteção de Dados (ANPD)
          </a>
          .
        </p>
      </Secao>

      <Secao id="menores" titulo="10. Crianças e adolescentes">
        <p>
          O cadastro no SafeZone é destinado a maiores de 18 anos. Adolescentes podem usar o serviço com a autorização e
          o acompanhamento dos pais ou responsáveis. Não coletamos de propósito dados de crianças menores de 12 anos; se
          isso acontecer, apagaremos os dados assim que soubermos. Informações sobre crianças dentro de um pedido de ajuda
          são usadas apenas para o atendimento e no melhor interesse delas (art. 14 da LGPD).
        </p>
      </Secao>

      <Secao id="mudancas" titulo="11. Mudanças nesta política">
        <p>
          Podemos atualizar esta política quando o SafeZone mudar ou a lei exigir. A versão e a data ficam no topo da
          página. Se a mudança for importante, avisaremos no app e, quando a base legal for o consentimento, pediremos
          um novo aceite.
        </p>
      </Secao>

      <Secao id="contato" titulo="12. Contato">
        <p>
          Dúvidas sobre privacidade: <Dado>{CONTROLADOR.encarregadoEmail}</Dado>. Veja também os{' '}
          <Link href="/legal/termos" className="font-semibold underline underline-offset-2">
            Termos de uso
          </Link>
          .
        </p>
      </Secao>
    </>
  )
}
