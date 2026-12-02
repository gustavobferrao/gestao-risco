# SafeZone — Plano: login com Google, aba "Meu SOS" e simulação no simpósio

Atualizado em 02/12/2026. Base: branch `main` (depois do deploy em Vercel, Render e TiDB Cloud).

## Resumo

São três frentes, nesta ordem:

1. **Login com Google** — substitui a identificação pelo cabeçalho `X-Usuario-Id`, que qualquer pessoa consegue forjar, por um token assinado. Também é o que permite a um visitante do estande entrar no app em segundos.
2. **"Meu chamado" vira "Meu SOS"** — nome mais emergencial e um indicador de situação ao vivo na aba.
3. **Simulação no simpósio** — estande no pátio com uma simulação contínua. A faculdade (São Paulo) é o ponto fixo de todo usuário novo, e um modo demonstração separa a simulação dos dados reais.

A frente 3 depende da 1: sem login rápido, ninguém para no estande para preencher CPF e CEP.

## Decisões

| Tema | Decisão |
| --- | --- |
| Formato da apresentação | Estande em pátio aberto, com visitantes chegando aos poucos |
| Localização na simulação | Sem GPS. A faculdade é o endereço inicial de todo usuário novo e a referência para alertas, abrigos e distâncias |
| Login | Google (OpenID Connect) no front; a API valida e emite o próprio token |

**Pendentes (decidir antes de começar a frente correspondente):**

- [ ] Nome da faculdade e endereço do campus (coordenadas e áreas da simulação)
- [ ] Endereço da faculdade só para quem entra pelo QR code do evento, ou para todo usuário novo (recomendado: para todos, mas editável no menu da conta)
- [ ] Login com senha: manter só para agentes, manter para todos ou remover (recomendado: só para agentes)
- [ ] CPF e telefone: tornar opcionais (recomendado, por privacidade) ou pedir depois do primeiro login
- [ ] Nome final da aba: "Meu SOS" (recomendado), "Socorro" ou "Meu pedido de socorro"
- [ ] Plano do Render no dia do evento: gratuito ou Starter por um mês

---

## Frente 1 — Login com Google

### Situação atual

- A API identifica o usuário pelo cabeçalho `X-Usuario-Id`, usado em 8 controllers (`Abrigo`, `Agente`, `Alerta`, `AreaRisco`, `AvisoSeguro`, `PedidoAjuda`, `Usuario` e o `GlobalExceptionHandler`).
- O login (`AuthService.login`) compara a senha com BCrypt e devolve o usuário; o front guarda a sessão no `localStorage` (`auth-context.jsx`).
- `client.js` já isola o cabeçalho num lugar só: é ali que ele vira `Authorization: Bearer <token>`.
- A tabela `usuario` exige `cpf`, `telefone` e `senha_hash`, dados que o Google não fornece.

### Como fica

```mermaid
sequenceDiagram
    participant U as Usuário
    participant F as Front (Vercel)
    participant G as Google
    participant A as API (Render)
    participant B as TiDB

    U->>F: toca em "Entrar com Google"
    F->>G: login (Google Identity Services)
    G-->>F: ID token (JWT assinado pelo Google)
    F->>A: POST /api/auth/google { idToken }
    A->>G: confere assinatura e audiência (chaves públicas do Google)
    A->>B: busca usuário pelo google_sub ou e-mail; cria se não existir
    A-->>F: token do SafeZone (JWT) + dados do usuário
    F->>A: demais chamadas com Authorization: Bearer <token>
```

O ganho de segurança vem do último passo: a API passa a aceitar só tokens assinados e deixa de aceitar `X-Usuario-Id`.

Por que não deixar o Spring fazer o login com cookie de sessão: front e API ficam em domínios diferentes (`vercel.app` e `onrender.com`), e o Safari e outros navegadores bloqueiam cookies entre domínios.

### Configuração no Google Cloud

1. Criar um projeto no Google Cloud Console e configurar a **tela de consentimento OAuth** (tipo External), com os escopos básicos `openid`, `email` e `profile`.
2. Criar uma credencial **ID do cliente OAuth** do tipo "Aplicativo da Web", com estas **origens JavaScript autorizadas**:
   - `http://localhost:3000`
   - `https://<projeto>.vercel.app`
3. **Publicar o app** (sair do modo "Teste") antes do evento. Em modo de teste só entram os usuários cadastrados como testadores. Com os escopos básicos, a publicação não exige a verificação do Google.

### Banco (script novo em `database/tidb/` e equivalente para o MySQL local)

```sql
ALTER TABLE usuario MODIFY cpf CHAR(11) NULL;
ALTER TABLE usuario MODIFY telefone VARCHAR(15) NULL;
ALTER TABLE usuario MODIFY senha_hash VARCHAR(255) NULL;
ALTER TABLE usuario ADD COLUMN google_sub VARCHAR(64) NULL;
ALTER TABLE usuario ADD CONSTRAINT uq_usuario_google_sub UNIQUE (google_sub);
```

- Os CHECKs atuais continuam válidos: valor nulo passa no CHECK, e o `UNIQUE` aceita vários nulos.
- `google_sub` é o identificador fixo da conta Google. O e-mail pode mudar; o `sub`, não.
- Rodar no TiDB **antes** do deploy da API, porque a produção usa `JPA_DDL_AUTO=none`.

### API

1. **Dependências:** `spring-boot-starter-security` e `spring-boot-starter-oauth2-resource-server`. O segundo valida tanto o token do Google quanto o token próprio.
2. **`POST /api/auth/google`:** recebe o `idToken` e valida assinatura, emissor (`accounts.google.com`), audiência (o `GOOGLE_CLIENT_ID`), validade e `email_verified`. Depois:
   - procura o usuário por `google_sub`; se não achar, procura por e-mail e grava o `google_sub` (é assim que um agente já cadastrado passa a entrar pelo Google);
   - se não existir, cria um CIDADÃO com nome e e-mail do Google, sem CPF, telefone ou senha, e com o endereço padrão da faculdade (Frente 3);
   - registra o consentimento na tabela `consentimento` no primeiro acesso;
   - devolve um JWT do SafeZone com `sub` = id do usuário e `perfil`, válido por algumas horas.
3. **`SecurityFilterChain`:** rotas públicas (`GET` de alertas, áreas, abrigos, localidades, previsão, CEP, Swagger e `/api/auth/**`) liberadas; o resto exige token. CORS configurado dentro do Spring Security, reaproveitando `CORS_ALLOWED_ORIGINS`.
4. **Trocar `@RequestHeader("X-Usuario-Id")`** pelo id que vem do token (`@AuthenticationPrincipal Jwt` ou um helper `usuarioAtual()`) nos 8 controllers. A regra "só agente pode" continua no `UsuarioService.exigirAgente`.
5. **Login com senha:** conforme a decisão pendente. Se ficar só para agentes, o `/api/auth/login` passa a devolver o mesmo JWT e recusa contas de cidadão.
6. **Variáveis novas no Render:** `GOOGLE_CLIENT_ID` e `JWT_SECRET` (uma string aleatória de pelo menos 32 bytes).
7. **Testes:** atualizar os testes de controller que enviam `X-Usuario-Id` para usar um JWT de teste (`spring-security-test`, `jwt()`).

### Front

1. Botão "Entrar com Google" na `login-screen.jsx`, usando o Google Identity Services (por exemplo, o pacote `@react-oauth/google`).
2. `auth-context.jsx` guarda o token do SafeZone; `client.js` envia `Authorization: Bearer <token>`.
3. Resposta 401 da API: limpar a sessão e voltar ao login.
4. Cadastro com CPF e CEP sai do caminho principal. Se a decisão for pedir mais dados, isso vira um passo opcional depois do primeiro login.
5. **Variável nova na Vercel:** `NEXT_PUBLIC_GOOGLE_CLIENT_ID`.

### Pronto quando

- [ ] Um usuário novo entra só com o Google, sem preencher formulário
- [ ] Um agente já cadastrado entra pelo Google com o mesmo e-mail e continua agente
- [ ] Uma chamada com `X-Usuario-Id` e sem token recebe 401
- [ ] Os testes da API passam com o JWT de teste

---

## Frente 2 — "Meu chamado" vira "Meu SOS"

### Textos

| Onde | Hoje | Novo |
| --- | --- | --- |
| `frontend/lib/i18n.js` → `tab.claim` (pt) | Meu chamado | Meu SOS |
| `frontend/lib/i18n.js` → `sos.viewClaim` (pt) | Ver meu chamado | Acompanhar meu SOS |
| `frontend/components/claim-page.jsx` (título) | Meu chamado | Meu SOS |
| `frontend/components/sos-button.jsx` (texto após o envio) | Acompanhe em "Meu chamado"… | Acompanhe em "Meu SOS"… |
| `i18n.js` em inglês e espanhol | equivalentes | "My SOS" / "Mi SOS" |

Vale também mover os textos fixos do `claim-page.jsx` e do `sos-button.jsx` para o `i18n.js`, para não ficarem só em português.

### Indicador de situação

- Com pedido aberto, a aba mostra um ponto vermelho pulsando e a situação: *Aguardando*, *Equipe a caminho* ou *Concluído*.
- Sem pedido, a aba fica neutra.
- Os dados já existem: o `safezone-app.jsx` recarrega o pedido a cada 20 segundos.

---

## Frente 3 — Simulação no simpósio

### Formato

Estande no pátio, com visitantes chegando e saindo. Cada visitante vive uma rodada curta (2 a 3 minutos), e uma TV no estande mostra o painel da Defesa Civil.

**Roteiro do visitante:**

1. Escaneia o QR code do banner e entra com o Google.
2. Já "está" na faculdade, sem formulário. Recebe uma carta de situação sorteada (ex.: "você está no estacionamento, com uma pessoa idosa, a água está subindo").
3. Recebe o alerta crítico, que toma a tela do celular.
4. Decide: manda SOS, vai a um abrigo ou marca "Estou seguro".
5. Vê o pedido mudar para "Equipe a caminho" quando o agente do estande atende.
6. Vê o resultado no telão (ex.: "127 pessoas em segurança hoje").

### 3.1 Faculdade como ponto fixo

- Todo usuário novo ganha um `endereco_usuario` com a cidade de São Paulo e as coordenadas da faculdade.
- Valor novo no enum `OrigemCoordenada`, por exemplo `PADRAO`, para distinguir esse endereço de um informado pelo usuário (`GPS`, `GEOCODIFICADO`).
- O usuário pode trocar pelo próprio endereço no menu da conta (conforme a decisão pendente).
- Coordenadas e endereço ficam em variáveis (`ENDERECO_PADRAO_LAT`, `ENDERECO_PADRAO_LNG`, `ENDERECO_PADRAO_CEP`), não fixos no código.

### 3.2 Campus como mapa da simulação

Para o mapa não mostrar um ponto só, o campus é dividido em áreas de risco e abrigos reais. A preencher quando a faculdade for definida:

| Tipo | Local no campus | Risco ou vagas | Latitude | Longitude |
| --- | --- | --- | --- | --- |
| Área de risco | Estacionamento | Alagamento | | |
| Área de risco | Quadra aberta | Vendaval | | |
| Área de risco | (bloco perto de encosta ou córrego, se houver) | Deslizamento ou alagamento | | |
| Abrigo | Ginásio | vagas: | | |
| Abrigo | Auditório | vagas: | | |
| Abrigo | Biblioteca | vagas: | | |

- Vai num script `database/simulacao/01_campus.sql`, que cria as áreas e os abrigos dentro de São Paulo.
- Ao entrar, o visitante é sorteado numa das áreas, ou escaneia o QR code impresso na área correspondente do banner.

### 3.3 Modo demonstração (separar simulação de dados reais)

Hoje o morador recebe **todos os alertas da cidade dele** (filtro por código IBGE em `safezone-app.jsx`). Como a faculdade fica em São Paulo, um alerta da simulação chegaria a qualquer usuário real de São Paulo, e o visitante veria alertas reais misturados à simulação.

1. Marcar como simulação os usuários que entram pelo QR code do evento (ex.: `?evento=simposio` na URL) e os alertas, pedidos e avisos criados no estande (coluna `simulacao BOOLEAN DEFAULT FALSE`).
2. Usuário de simulação vê só alertas de simulação; usuário real nunca vê alertas de simulação. O filtro fica na API, não só no front.
3. Faixa **"SIMULAÇÃO"** fixa no topo do app e no alerta crítico, para quem passar e vir a tela não achar que é real.
4. Script `database/simulacao/99_reset.sql` que apaga tudo marcado como simulação, para ensaiar e para limpar depois do evento.

### 3.4 Alertas por área (melhoria do produto)

Trocar o filtro "mesma cidade" por "dentro da área do alerta" (raio ou área de risco cadastrada). Em São Paulo isso faz diferença real: um alerta para um bairro não deveria chegar à cidade inteira. Na simulação, é o que faz o alerta do estacionamento chegar só a quem está nele.

### 3.5 Atualização rápida durante o evento

- Hoje o cidadão busca alertas a cada 60 s e o agente busca pedidos a cada 20 s. Na simulação, os dois passam para 3 a 5 s, só para usuários de simulação.
- Uma tela "telão" para a TV: mapa do campus em tela cheia, contadores (em segurança, SOS abertos, tempo médio de atendimento) e ocupação dos abrigos. Pode reaproveitar as views `vw_painel_cidade` e `vw_ocupacao_abrigos` do script TiDB.

### 3.6 Opcional: tempestade roteirizada

Um ciclo automático a cada 5 a 10 minutos (risco sobe, alerta dispara, abrigos enchem, reset) para o estande ter movimento mesmo quando a equipe está conversando. Fazer só se sobrar tempo; o roteiro conduzido pelo agente já funciona.

### 3.7 Logística do evento

- [ ] Banner com o mapa do campus e os QR codes (geral e por área)
- [ ] Cartas de situação (impressas ou sorteadas no app)
- [ ] TV ou monitor com o telão; celular ou notebook do agente
- [ ] Roteador ou hotspot próprio para a TV e o agente
- [ ] Modo alto contraste ligado por padrão na simulação (sol no pátio)
- [ ] Alerta visual forte e vibração. A vibração funciona no Android; o Safari do iPhone não aceita.
- [ ] API acordada: um serviço de monitoramento acessando a URL a cada 5 a 10 minutos durante o evento
- [ ] Decidir o plano do Render para o dia (0,1 CPU no gratuito)
- [ ] Vídeo gravado do fluxo completo como plano B
- [ ] Ensaio completo com 5 a 10 celulares, incluindo o reset

---

## Ordem de execução

1. **Frente 2** — pequena, entra primeiro e já melhora a apresentação.
2. **Frente 1** — banco → API → front → Google Cloud → deploy.
3. **Frente 3** — endereço padrão e campus → modo demonstração → atualização rápida e telão → logística → ensaio.

Cada frente vai numa branch própria a partir da `develop` (`feat/meu-sos`, `feat/login-google`, `feat/simulacao-simposio`), com pull request para a `develop` e depois para a `main`. Mudanças de banco rodam no TiDB antes do merge na `main`.

## Riscos

- **Google em modo de teste no dia:** visitantes não conseguem entrar. Publicar o app com antecedência e testar com uma conta de fora da equipe.
- **Alertas da simulação vazando para usuários reais** de São Paulo, se a 3.3 não estiver pronta. Não apresentar sem ela.
- **Render gratuito lento ou dormindo** com vários celulares ao mesmo tempo.
- **Internet do pátio:** a TV e o agente dependem do hotspot próprio; os visitantes, do 4G ou 5G.
- **Dados pessoais:** mesmo com o Google, o app guarda nome e e-mail de visitantes. Mostrar o aviso de consentimento e rodar o reset depois do evento.
