import Link from 'next/link'
import { Dado, Indice, Lista, Secao } from '../componentes'
import { CONTROLADOR, VERSAO_DOCUMENTOS, VIGENCIA_DOCUMENTOS } from '../dados-controlador'

export const metadata = {
  title: 'Termos de uso — SafeZone',
  description: 'Regras de uso do SafeZone: cadastro, responsabilidades, pedidos de ajuda e limites do serviço.',
}

const SECOES = [
  ['aceite', 'Aceite'],
  ['servico', 'O que é o SafeZone'],
  ['emergencia', 'Em emergência, ligue'],
  ['conta', 'Cadastro e conta'],
  ['uso', 'Uso permitido e proibido'],
  ['agentes', 'Perfil de agente'],
  ['informacoes', 'Alertas, previsões e mapas'],
  ['disponibilidade', 'Disponibilidade'],
  ['responsabilidade', 'Responsabilidades'],
  ['propriedade', 'Propriedade intelectual'],
  ['encerramento', 'Encerramento da conta'],
  ['alteracoes', 'Alterações destes termos'],
  ['lei', 'Lei aplicável e foro'],
  ['contato', 'Contato'],
]

export default function TermosUsoPage() {
  return (
    <>
      <div>
        <h1 className="text-3xl font-extrabold sm:text-4xl">Termos de uso</h1>
        <p className="mt-2 text-base text-ink2">
          Versão {VERSAO_DOCUMENTOS}, em vigor desde {VIGENCIA_DOCUMENTOS}.
        </p>
        <p className="mt-4 text-lg leading-relaxed">
          Estes termos são o acordo entre você e <Dado>{CONTROLADOR.nome}</Dado> (CNPJ <Dado>{CONTROLADOR.cnpj}</Dado>),
          responsável pelo SafeZone. Leia com atenção: eles dizem o que o serviço faz, o que não faz e o que esperamos de
          quem usa.
        </p>
      </div>

      <Indice secoes={SECOES} />

      <Secao id="aceite" titulo="1. Aceite">
        <p>
          Ao criar uma conta, marcando &quot;Li e aceito os Termos de uso e a Política de privacidade&quot;, ou ao entrar com
          a sua conta Google, você declara que leu e concorda com estes termos e com a{' '}
          <Link href="/legal/privacidade" className="font-semibold underline underline-offset-2">
            Política de privacidade
          </Link>
          . Se não concordar, não use o SafeZone.
        </p>
      </Secao>

      <Secao id="servico" titulo="2. O que é o SafeZone">
        <p>
          O SafeZone é uma plataforma gratuita de gestão de riscos climáticos em áreas urbanas. Pelo app, moradores
          recebem alertas de enchentes, alagamentos e deslizamentos, consultam o mapa de áreas de risco e os abrigos
          próximos, pedem ajuda e avisam que estão seguros. Agentes da Defesa Civil e de órgãos responsáveis emitem
          alertas, gerenciam abrigos e atendem os pedidos.
        </p>
      </Secao>

      <Secao id="emergencia" titulo="3. Em emergência, ligue">
        <p className="rounded-xl border-l-4 border-crit bg-crit-soft p-4 font-semibold text-crit-ink">
          O SafeZone complementa, mas não substitui, os canais oficiais de emergência. Se houver risco imediato à vida,
          ligue para a Defesa Civil (199), os Bombeiros (193), o SAMU (192) ou a Polícia Militar (190), e siga sempre
          as orientações das autoridades no local.
        </p>
        <p>
          Um pedido de ajuda feito pelo app depende de internet, de o serviço estar no ar e de haver agentes disponíveis
          para atender. Não há garantia de prazo de atendimento.
        </p>
      </Secao>

      <Secao id="conta" titulo="4. Cadastro e conta">
        <Lista
          itens={[
            'O cadastro é para maiores de 18 anos. Adolescentes podem usar com autorização e acompanhamento dos responsáveis.',
            'Informe dados verdadeiros e mantenha telefone e endereço atualizados: é por eles que a Defesa Civil consegue te encontrar.',
            'Cada pessoa pode ter uma única conta, ligada ao seu CPF.',
            'Você é responsável por guardar sua senha e as respostas das perguntas de segurança. Não compartilhe com ninguém. Se suspeitar que alguém entrou na sua conta, troque a senha: isso encerra as sessões abertas em outros aparelhos.',
            'Ao entrar com o Google, o acesso à sua conta também depende da segurança da sua conta Google.',
          ]}
        />
      </Secao>

      <Secao id="uso" titulo="5. Uso permitido e proibido">
        <p>Você se compromete a usar o SafeZone só para o que ele foi feito: se proteger e ajudar a proteger outras pessoas. É proibido:</p>
        <Lista
          itens={[
            'fazer pedidos de ajuda falsos ou de brincadeira (trote). Além de tirar a equipe de quem realmente precisa, anunciar desastre ou perigo inexistente é contravenção penal (art. 41 da Lei de Contravenções Penais);',
            'usar dados de outra pessoa ou se passar por outra pessoa ou por agente público;',
            'publicar conteúdo ofensivo, discriminatório ou ilegal nas mensagens;',
            'tentar acessar contas ou dados de outras pessoas, burlar limites de acesso ou atacar o sistema;',
            'copiar dados do SafeZone de forma automatizada (robôs, raspagem) sem autorização.',
          ]}
        />
        <p>
          Quem descumprir estas regras pode ter a conta suspensa ou excluída, sem prejuízo das medidas legais cabíveis.
        </p>
      </Secao>

      <Secao id="agentes" titulo="6. Perfil de agente">
        <p>
          Contas de agente são criadas por outro agente do mesmo órgão e dão acesso a dados pessoais de moradores, como
          nome, telefone e local dos pedidos de ajuda. O agente se compromete a:
        </p>
        <Lista
          itens={[
            'usar esses dados apenas para o atendimento de emergências e a gestão de riscos;',
            'não copiar, divulgar ou guardar os dados fora do SafeZone sem necessidade do serviço;',
            'emitir alertas com informações verdadeiras e responsáveis;',
            'avisar o órgão e o responsável pelo SafeZone se perceber uso indevido ou incidente de segurança;',
            'pedir a remoção do acesso de quem deixar o órgão.',
          ]}
        />
      </Secao>

      <Secao id="informacoes" titulo="7. Alertas, previsões e mapas">
        <Lista
          itens={[
            'Alertas são emitidos por agentes de órgãos responsáveis. O SafeZone mostra o alerta, mas o conteúdo é de quem o emitiu.',
            'Previsões do tempo vêm do INMET, e as previsões feitas com inteligência artificial são estimativas: podem errar e não devem ser a única base para decisões de segurança.',
            'Mapas, áreas de risco, distâncias e tempos a pé até abrigos são aproximados. As vagas dos abrigos podem mudar a qualquer momento.',
            'O modo de simulação, quando disponível, serve para treinamento e demonstração. Pedidos e avisos feitos nele são marcados como simulação e não acionam atendimento real.',
          ]}
        />
      </Secao>

      <Secao id="disponibilidade" titulo="8. Disponibilidade">
        <p>
          Trabalhamos para manter o SafeZone no ar, mas ele pode ficar indisponível por manutenção, falhas de internet,
          dos provedores de hospedagem ou de serviços de terceiros (como Google, ViaCEP e INMET). Podemos mudar,
          suspender ou encerrar funções, avisando com antecedência sempre que possível.
        </p>
      </Secao>

      <Secao id="responsabilidade" titulo="9. Responsabilidades">
        <p>
          O SafeZone é uma ferramenta de apoio à informação e à comunicação com os órgãos responsáveis. Nos limites
          permitidos pela lei, inclusive o Código de Defesa do Consumidor, não respondemos por danos causados por eventos
          da natureza, por decisões tomadas só com base nas informações do app, por informações erradas fornecidas por
          usuários ou terceiros, ou por indisponibilidades que não dependam de nós.
        </p>
        <p>Você responde pelas informações que envia e pelo uso que faz da sua conta.</p>
      </Secao>

      <Secao id="propriedade" titulo="10. Propriedade intelectual">
        <p>
          A marca, o nome, o visual e o código do SafeZone pertencem aos seus responsáveis. Os mapas usam dados do{' '}
          <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer" className="font-semibold underline underline-offset-2">
            OpenStreetMap
          </a>{' '}
          (© colaboradores do OpenStreetMap) e as previsões, dados do INMET. O conteúdo que você escreve continua seu; você
          nos autoriza a usá-lo apenas para operar o serviço.
        </p>
      </Secao>

      <Secao id="encerramento" titulo="11. Encerramento da conta">
        <p>
          Você pode pedir a exclusão da sua conta a qualquer momento pelo e-mail <Dado>{CONTROLADOR.encarregadoEmail}</Dado>.
          O endereço pode ser apagado direto no app, em Preferências. O que acontece com os dados depois da exclusão está
          explicado na{' '}
          <Link href="/legal/privacidade#retencao" className="font-semibold underline underline-offset-2">
            Política de privacidade
          </Link>
          .
        </p>
      </Secao>

      <Secao id="alteracoes" titulo="12. Alterações destes termos">
        <p>
          Podemos atualizar estes termos. A versão e a data ficam no topo da página. Mudanças importantes serão avisadas
          no app antes de valer; se você continuar usando o SafeZone depois disso, estará de acordo com a nova versão.
        </p>
      </Secao>

      <Secao id="lei" titulo="13. Lei aplicável e foro">
        <p>
          Estes termos seguem as leis do Brasil. Fica eleito o foro de <Dado>{CONTROLADOR.foro}</Dado>, ressalvado o
          direito do consumidor de propor ação no foro do seu domicílio.
        </p>
      </Secao>

      <Secao id="contato" titulo="14. Contato">
        <p>
          Dúvidas, sugestões ou denúncias de uso indevido: <Dado>{CONTROLADOR.encarregadoEmail}</Dado>.
        </p>
      </Secao>
    </>
  )
}
