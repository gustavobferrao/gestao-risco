# SafeZone: gestão de riscos climáticos

Aplicação web para gestão de riscos climáticos em áreas urbanas. A ideia central é que a população consiga **se precaver de catástrofes climáticas** (enchentes, alagamentos, deslizamentos) e que os órgãos responsáveis, como a Defesa Civil, consigam **avisar e atender** quem está em risco.

O projeto tem três partes:

| Parte | Pasta | Tecnologia |
|---|---|---|
| Banco de dados | [`database/`](database/) | MySQL 8 |
| API REST | [`backend/api/`](backend/api/) | Java 21 + Spring Boot 4 |
| Front-end | [`frontend/`](frontend/) | Next.js 16 + React 19 |

---

## Sumário

- [Funcionalidades](#funcionalidades)
- [Arquitetura](#arquitetura)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Como rodar localmente](#como-rodar-localmente)
- [Usuários de teste](#usuários-de-teste)
- [Variáveis de ambiente](#variáveis-de-ambiente)
- [API: endpoints](#api-endpoints)
- [Autenticação e perfis](#autenticação-e-perfis)
- [Testes](#testes)
- [Status do projeto](#status-do-projeto)
- [Deploy](#deploy)
- [Solução de problemas](#solução-de-problemas)

---

## Funcionalidades

### Para o morador (perfil `CIDADAO`)

- **Visão geral** com os alertas ativos da região, o abrigo recomendado e o chamado em andamento.
- **Alerta crítico em tela cheia**: quando há um alerta crítico ativo, ele cobre a tela com a instrução e a rota até o abrigo. Depois de dispensado, o mesmo alerta não volta a aparecer.
- **Mapa de riscos** (Leaflet + OpenStreetMap) com áreas de risco, abrigos e a posição do usuário, com filtros por nível de risco e por status.
- **Detalhe da área de risco**: descrição, população afetada, endereços e alertas ativos.
- **Abrigos próximos**, calculados a partir da localização do navegador, com vagas, distância, tempo estimado a pé e link de rota no Google Maps.
- **Previsão IA** e card do **El Niño**, com link para notícias externas.
- **Cadastro e login.**

### Para o agente (perfil `AGENTE`, funciona como administrador)

- **Painel** com contadores de alertas ativos, pedidos de ajuda e abrigos com vaga.
- **Alertas**: lista de alertas emitidos e emissão de alerta para uma ou mais áreas.
- **Histórico** de ocorrências climáticas e alertas, com filtros por classificação do evento e por período. O detalhe de cada área mostra também o histórico de ocorrências dela.
- **Equipe**: um agente cadastra outros agentes, que entram automaticamente no **mesmo órgão** de quem cadastrou.

> Algumas telas ainda usam dados simulados. Veja [Status do projeto](#status-do-projeto).

---

## Arquitetura

```
┌───────────────────────┐   HTTP + JSON    ┌───────────────────────┐   JPA/JDBC   ┌───────────┐
│  Front-end (Next.js)  │ ───────────────▶ │  API (Spring Boot)    │ ───────────▶ │  MySQL 8  │
│  localhost:3000       │ ◀─────────────── │  localhost:8080       │ ◀─────────── │           │
└───────────┬───────────┘                  └───────────────────────┘              └───────────┘
            │
            │  direto do navegador, sem passar pela API
            ▼
   OpenStreetMap (mapa) · Google Maps (rota) · geolocalização do navegador
```

- O front **nunca** acessa o banco: ele fala só com a API.
- O mapa, a geolocalização e a rota ficam no navegador. A API só calcula distâncias (abrigos próximos) a partir das coordenadas.
- O blueprint original do MVP, com o modelo de dados e as decisões de projeto, está em [`backend/api/docs/structure.md`](backend/api/docs/structure.md).

### Stack

| Camada | Tecnologias |
|---|---|
| Banco | MySQL 8.0.16+ (InnoDB, utf8mb4) |
| API | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Validation), Lombok, BCrypt (`spring-security-crypto`), springdoc-openapi (Swagger UI) |
| Front | Next.js 16 (App Router), React 19, Tailwind CSS 4, Leaflet + react-leaflet, lucide-react |
| Ferramentas | Maven Wrapper (`mvnw`), pnpm, Postman |

---

## Estrutura do repositório

```
gestao-risco/
├── database/
│   ├── Gestão_risco.sql          # 1º: cria o banco gestao_riscos, as tabelas e os dados de teste
│   ├── 03_ajustes_mvp.sql        # 2º: ajustes do MVP (nível de risco, coordenadas, perfil do usuário…)
│   ├── 04_usuarios_teste.sql     # 3º: senhas reais para um agente e um cidadão de teste (só dev)
│   ├── 05_endereco_cidades.sql   # 4º: cidades atendidas, endereço do usuário e consentimento (LGPD)
│   ├── 06_somente_cidades_atendidas.sql # 5º: apaga tudo o que não é das 6 cidades atendidas
│   ├── 07_abrigos_candidatos_historico.sql # 6º: abrigos candidatos, histórico de desastres e fim do GPS
│   ├── 08_simulacao_centro_cidades.sql # 7º: riscos, alertas e abrigos de simulação perto do centro das cidades
│   ├── 09_pedidos_ajuda_cidade.sql # 8º: pedido de ajuda com cidade e horários do atendimento
│   ├── 10_aviso_seguro.sql         # 9º: aviso de "estou seguro" dos moradores
│   ├── 11_instrucao_alerta.sql     # 10º: instrução escrita pelo agente no alerta
│   ├── 12_views_triggers_procedures.sql # 11º: views de relatório, triggers de auditoria/regras e procedures
│   └── tidb/                       # só para a produção no TiDB Cloud (ver Deploy)
│
├── backend/api/
│   ├── src/main/java/br/com/gestaorisco/api/
│   │   ├── controller/           # endpoints REST
│   │   ├── service/              # regras de negócio
│   │   ├── repository/           # acesso ao banco (Spring Data JPA)
│   │   ├── model/                # entidades JPA e enums
│   │   ├── dto/                  # request/response da API
│   │   ├── handler/              # tratamento global de erros (ProblemDetail)
│   │   └── config/               # CORS e BCrypt
│   ├── src/test/                 # testes de controllers e services
│   ├── postman/                  # coleção e ambiente do Postman
│   ├── docs/structure.md         # blueprint do MVP
│   ├── docs/plano-de-deploy/     # plano de deploy (Vercel + Render + TiDB Cloud)
│   ├── Dockerfile                # imagem da API para o Render
│   └── .env.example              # modelo das variáveis do banco
│
└── frontend/
    ├── app/                      # layout e página (App Router)
    ├── components/               # telas e componentes (morador, agente, mapa, cadastro…)
    │   └── agent/                # telas exclusivas do agente
    ├── lib/
    │   ├── api/                  # cliente HTTP, serviços, adaptadores e hook useApi
    │   ├── auth-context.jsx      # sessão do usuário logado
    │   └── …                     # hooks e utilitários (localização, máscaras, tema…)
    └── .env.example              # modelo das variáveis do front
```

---

## Como rodar localmente

### Pré-requisitos

- **MySQL 8.0.16+**
- **Java 21** (JDK). O Maven não precisa ser instalado: o projeto usa o `mvnw`.
- **Node.js 20.9+** e **pnpm** (`npm install -g pnpm`)

### 1. Banco de dados

Rode os scripts **nesta ordem**, num cliente MySQL (Workbench, DBeaver ou linha de comando):

```bash
mysql -u root -p < "database/Gestão_risco.sql"
mysql -u root -p gestao_riscos < database/03_ajustes_mvp.sql
mysql -u root -p gestao_riscos < database/04_usuarios_teste.sql
mysql -u root -p gestao_riscos < database/05_endereco_cidades.sql
mysql -u root -p gestao_riscos < database/06_somente_cidades_atendidas.sql
mysql -u root -p gestao_riscos < database/07_abrigos_candidatos_historico.sql
mysql -u root -p gestao_riscos < database/08_simulacao_centro_cidades.sql
mysql -u root -p gestao_riscos < database/09_pedidos_ajuda_cidade.sql
mysql -u root -p gestao_riscos < database/10_aviso_seguro.sql
mysql -u root -p gestao_riscos < database/11_instrucao_alerta.sql
mysql -u root -p --default-character-set=utf8mb4 gestao_riscos < database/12_views_triggers_procedures.sql
```

> O `06_somente_cidades_atendidas.sql` apaga, sem volta, os registros de cidades fora do escopo (Santos, Ubatuba, Franco da Rocha, Cubatão, Blumenau e Porto Alegre). Num banco que já tem dados, faça um `mysqldump` antes e rode-o uma vez só.
>
> O `07_abrigos_candidatos_historico.sql` também roda uma vez só: carrega 163 escolas, faculdades e ginásios públicos (OpenStreetMap) como abrigos **candidatos**, que um agente confirma na tela de Abrigos, e 183 desastres do Atlas Digital de Desastres. Ele também apaga os pontos de GPS guardados no endereço dos usuários.
>
> O `08_simulacao_centro_cidades.sql` monta a demonstração: uma área de risco perto do centro de cada cidade, com um alerta ativo de simulação, e os 2 locais reais mais perto dela confirmados como abrigo (capacidade simulada). Ele apaga os 6 abrigos de teste inventados e encerra os alertas de áreas fora do raio da cidade. Pode rodar de novo sem duplicar nada.
>
> O `09_pedidos_ajuda_cidade.sql` roda uma vez só: dá ao pedido de ajuda a cidade (para o agente filtrar pela região dele) e os horários de início e fim do atendimento.
>
> O `10_aviso_seguro.sql` roda uma vez só: cria a tabela dos avisos de "estou seguro", que o agente vê no painel.
>
> O `11_instrucao_alerta.sql` roda uma vez só: guarda no alerta a instrução que o agente escreve para os moradores.
>
> O `12_views_triggers_procedures.sql` cria a tabela `auditoria`, 12 views de relatório (`vw_*`), 22 triggers de regra de negócio e auditoria (`trg_*`) e 13 stored procedures (`sp_*`). Pode rodar de novo: recria os objetos e mantém a auditoria. Precisa de um cliente que entenda `DELIMITER` (mysql CLI, Workbench ou DBeaver em modo script).

> ⚠️ O primeiro script começa com `DROP DATABASE IF EXISTS gestao_riscos`: ele **apaga** o banco, se já existir. O `04_usuarios_teste.sql` é só para desenvolvimento e **não deve ser rodado em produção**.

### 2. API (Spring Boot)

```bash
cd backend/api
cp .env.example .env      # depois edite o .env com o usuário e a senha do seu MySQL
./mvnw spring-boot:run    # no Windows (cmd/PowerShell): mvnw.cmd spring-boot:run
```

A API sobe em **http://localhost:8080**. Para conferir:

- `GET http://localhost:8080/api/alertas` deve devolver um JSON com os alertas
- Swagger UI: **http://localhost:8080/swagger-ui.html**

> O `.env` é lido a partir da pasta onde a API é executada: de `backend/api` (mvnw) ou da raiz do repositório (IntelliJ). Os dois caminhos já estão configurados no `application.yaml`.

### 3. Front-end (Next.js)

Em outro terminal:

```bash
cd frontend
cp .env.example .env.local
pnpm install
pnpm dev
```

Abra **http://localhost:3000**.

> A API e o front são **processos separados**: subir um não sobe o outro. Deixe os dois terminais abertos.

---

## Usuários de teste

O script [`database/04_usuarios_teste.sql`](database/04_usuarios_teste.sql) define senhas reais para dois usuários do banco de teste. **Os e-mails e senhas estão no cabeçalho do próprio script.**

| Perfil | O que abre no login |
|---|---|
| Agente (Defesa Civil, órgão 1) | Painel do agente. É o "primeiro administrador", que pode cadastrar outros agentes na aba **Equipe** |
| Cidadão | Painel do morador |

Também dá para criar um morador novo pela tela **Criar conta**.

> Os demais usuários do script principal têm senhas fictícias e **não** conseguem fazer login.

---

## Variáveis de ambiente

### API: `backend/api/.env`

| Variável | Exemplo | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/gestao_riscos` | URL JDBC do banco |
| `DB_USERNAME` | `root` | Usuário do MySQL |
| `DB_PASSWORD` | *(sua senha)* | Senha do MySQL |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | *Opcional.* Origens liberadas para o front, separadas por vírgula. O padrão é `http://localhost:3000` |
| `PORT` | `8080` | *Opcional.* Porta da API. O padrão é `8080`; o Render define a dele |
| `JPA_DDL_AUTO` | `update` | *Opcional.* O que o Hibernate faz com as tabelas ao subir. O padrão é `update`; em produção use `none` |
| `DB_POOL_SIZE` | `5` | *Opcional.* Máximo de conexões abertas com o banco. O padrão é `5` |
| `JWT_SECRET` | *(string aleatória)* | **Obrigatória.** Assina o token do SafeZone; pelo menos 32 bytes (`openssl rand -base64 48`). Sem ela a API não sobe |
| `JWT_EXPIRACAO_HORAS` | `12` | *Opcional.* Validade do token. O padrão é `12` |
| `GOOGLE_CLIENT_ID` | `<id>.apps.googleusercontent.com` | *Opcional.* ID do cliente OAuth do Google Cloud. Vazio deixa o login com Google desligado |
| `FRONTEND_URL` | `http://localhost:3000` | *Opcional.* Endereço do front, base do link de "esqueci a senha". O padrão é `http://localhost:3000` |
| `BREVO_API_KEY` | *(chave da API do Brevo)* | *Opcional.* Envia o e-mail de "esqueci a senha" pela API HTTP do Brevo (o Render gratuito bloqueia SMTP). Vazio deixa o envio desligado |
| `EMAIL_REMETENTE` | `safezone@seudominio.com` | *Opcional.* Remetente verificado no painel do Brevo (Senders) |

### Front: `frontend/.env.local`

| Variável | Exemplo | Descrição |
|---|---|---|
| `NEXT_PUBLIC_API_URL` | `http://localhost:8080` | URL base da API, sem barra no final |
| `NEXT_PUBLIC_MAP_TILES_URL` | `https://tile.openstreetmap.org/{z}/{x}/{y}.png` | *Opcional.* Servidor dos blocos do mapa. Em produção, use um provedor próprio: o servidor público do OSM não é para uso intenso |
| `NEXT_PUBLIC_GOOGLE_CLIENT_ID` | `<id>.apps.googleusercontent.com` | *Opcional.* Mesmo ID do cliente OAuth da API. Vazio esconde o botão "Continuar com o Google" |

> Nunca commite `.env` nem `.env.local`: os dois já estão no `.gitignore`.

---

## API: endpoints

Base: `http://localhost:8080`. Todas as respostas são JSON. Os erros seguem o padrão **ProblemDetail** (RFC 9457), com `status`, `detail` e, em erros de validação, `campos` (erros por campo).

**Usuário** indica que a rota exige o token do SafeZone no cabeçalho `Authorization: Bearer <token>` (veja [Autenticação](#autenticação-e-perfis)).

| Método | Rota | Usuário | Descrição |
|---|---|---|---|
| `POST` | `/api/auth/cadastro` | — | Cadastro público (sempre cria `CIDADAO`); devolve `{ token, usuario }` |
| `POST` | `/api/auth/login` | — | Login com e-mail e senha; devolve `{ token, usuario }` (`id`, `nome`, `perfil`, `orgaoId`, `orgaoNome`) |
| `POST` | `/api/auth/esqueci-senha` | — | Recebe `{ email }` e envia um link de redefinição (uso único, 30 min). Responde sempre `202` com a mesma mensagem, exista ou não a conta |
| `POST` | `/api/auth/redefinir-senha` | — | Recebe `{ token, novaSenha }` e troca a senha; `204`, ou `422` se o link for inválido, usado ou vencido |
| `POST` | `/api/auth/google` | — | Login com Google: recebe `{ idToken }`, cria um `CIDADAO` no primeiro acesso e devolve `{ token, usuario }` |
| `POST` | `/api/agentes` | agente | Um agente cadastra outro agente (no mesmo órgão) |
| `GET` | `/api/alertas` | — | Lista alertas (filtros: `status`, `areaId`) |
| `POST` | `/api/alertas` | agente | Emite alerta para uma ou mais áreas |
| `PATCH` | `/api/alertas/{id}/status` | agente | Encerra ou cancela um alerta do próprio órgão |
| `GET` | `/api/areas-risco` | — | Lista áreas (filtros: `localidadeId`, `nivel`, `zona`) |
| `GET` | `/api/areas-risco/{id}` | — | Detalhe: endereços, alertas ativos e histórico |
| `GET` | `/api/areas-risco/{id}/historico` | — | Histórico de ocorrências da área |
| `POST` | `/api/areas-risco/{id}/ocorrencias` | agente | Registra uma ocorrência climática na área |
| `GET` | `/api/abrigos/proximos` | — | Abrigos mais próximos (`lat`, `lng`, `limite` opcional) |
| `GET` | `/api/localidades` | — | Lista localidades |
| `GET` | `/api/eventos-climaticos` | — | Catálogo de eventos climáticos |
| `POST` | `/api/pedidos-ajuda` | usuário | Cidadão abre um pedido de ajuda |
| `GET` | `/api/pedidos-ajuda/meus` | usuário | Pedidos do próprio usuário |
| `GET` | `/api/pedidos-ajuda` | agente | Fila de pedidos (filtro `status`; padrão `ABERTO`) |
| `PATCH` | `/api/pedidos-ajuda/{id}/status` | agente | Avança o pedido (`ABERTO` → `EM_ATENDIMENTO` → `CONCLUIDO`, ou `CANCELADO`) |

A coleção do Postman com exemplos de todas as rotas está em [`backend/api/postman/`](backend/api/postman/). Importe a coleção e o ambiente `local`.

---

## Autenticação e perfis

- O **perfil vem do banco**: no login, a API devolve `CIDADAO` ou `AGENTE`, e o front abre o painel correspondente.
- O **cadastro público** sempre cria cidadão. **Agentes** são cadastrados por outro agente (aba **Equipe**) e herdam o órgão dele. O primeiro agente vem do script `04_usuarios_teste.sql`.
- As senhas são guardadas com **BCrypt**.
- Dá para entrar com **e-mail e senha** ou com **Google**. No primeiro acesso pelo Google, a API cria um cidadão só com nome e e-mail (sem CPF, telefone ou senha). Quem já tem conta com o mesmo e-mail, inclusive agente, passa a poder entrar pelo Google e continua com o mesmo perfil.
- Depois do login, a API devolve um **token do SafeZone** (JWT assinado pela própria API, válido por 12 horas). O front envia o token em `Authorization: Bearer <token>`; o id do usuário sai do token, nunca de um cabeçalho que o cliente possa forjar. Token ausente, vencido ou adulterado recebe **401**.
- Leituras públicas (alertas, áreas, abrigos, localidades, previsão, CEP e a documentação Swagger) não exigem token.

---

## Testes

### API

```bash
cd backend/api
./mvnw test
```

Testes de controllers (`@WebMvcTest`) e de services (Mockito), cobrindo validações, códigos de status e regras de negócio.

### Front

```bash
cd frontend
pnpm build    # garante que o projeto compila
```

---

## Status do projeto

### ✅ Integrado à API

- Login, cadastro de morador, sessão e logout
- Cadastro de agentes pela aba Equipe
- Alertas (listagem, com atualização automática a cada 60 s)
- Áreas de risco, mapa real e detalhe da área
- Abrigos próximos pela localização do navegador
- Histórico de ocorrências do agente
- Lista de áreas no modal de novo alerta

### 🟡 Ainda simulado no front

| Funcionalidade | O que falta |
|---|---|
| Emitir e encerrar alerta | Ligar a `POST /api/alertas` e `PATCH /status`; hoje aparece com o selo "NÃO SALVO" |
| SOS e "Meu chamado" | Ligar a `POST /api/pedidos-ajuda` e `GET /meus` |
| Fila de pedidos do agente | Ligar a `GET /api/pedidos-ajuda` e `PATCH /status` |
| Lista e cadastro de abrigos do agente | A API ainda não tem endpoint para listar ou cadastrar abrigos |
| Previsão IA e El Niño | Não há endpoint; os textos são fixos |
| Pets nos abrigos e instrução do alerta | Não existem no banco nem na API |

### 🔜 Roadmap

1. Integrar as ações de escrita (alertas, SOS, fila de pedidos)
2. Endpoints de abrigos para o agente e `GET /api/ocorrencias` (histórico geral sem 1 + N requisições)
3. Provedor de mapas próprio para produção

---

## Deploy

A produção usa **Vercel** (front), **Render** (API em Docker) e **TiDB Cloud Starter** (banco), todos no plano gratuito. O passo a passo completo está em [`backend/api/docs/plano-de-deploy/plano-de-deploy.md`](backend/api/docs/plano-de-deploy/plano-de-deploy.md).

| Parte | Onde | Configuração |
|---|---|---|
| Front | Vercel, Root Directory `frontend` | `NEXT_PUBLIC_API_URL` = URL da API no Render, sem barra no final, e `NEXT_PUBLIC_GOOGLE_CLIENT_ID` |
| API | Render, Web Service Docker, Root Directory `backend/api` | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JPA_DDL_AUTO=none`, `DB_POOL_SIZE=5`, `CORS_ALLOWED_ORIGINS` = URL da Vercel, `JWT_SECRET`, `GOOGLE_CLIENT_ID`, `FRONTEND_URL` = URL da Vercel, `BREVO_API_KEY` e `EMAIL_REMETENTE` |
| Banco | TiDB Cloud Starter | Dump do banco local sem triggers e views, depois [`database/tidb/01_auditoria_views.sql`](database/tidb/01_auditoria_views.sql) |

O TiDB é compatível com MySQL, mas não tem triggers, stored procedures nem funções geográficas. Por isso:

- a API calcula distâncias com a fórmula de Haversine em SQL comum, que dá o mesmo resultado do `ST_Distance_Sphere` e roda nos dois bancos;
- o script 12 não roda no TiDB; a pasta `database/tidb/` tem a versão dele só com a tabela `auditoria` e as views;
- em produção, mudança de tabela não vem do Hibernate (`JPA_DDL_AUTO=none`): escreva o `ALTER TABLE` num script em `database/tidb/` e rode no TiDB antes do merge na `main`.

Para testar a imagem da API localmente (com o Docker ligado):

```bash
cd backend/api
docker build -t safezone-api .
docker run --rm -p 8080:8080 --env-file .env -e DB_URL=jdbc:mysql://host.docker.internal:3306/gestao_riscos safezone-api
```

---

## Solução de problemas

| Sintoma | Causa provável e solução |
|---|---|
| Front mostra "Não foi possível conectar ao servidor" | A API não está rodando ou `NEXT_PUBLIC_API_URL` está errada. Suba a API e confira o `.env.local` |
| Erro de **CORS** no console do navegador | O front está numa porta diferente de 3000. Rode na 3000 ou ajuste `CORS_ALLOWED_ORIGINS` na API |
| `pnpm dev` para logo na primeira execução com aviso de segurança do Next.js | É um aviso de atualização do Next. Rode o comando de novo; a solução definitiva é atualizar o Next.js |
| Login sempre responde "E-mail ou senha inválidos" | O `04_usuarios_teste.sql` não foi aplicado; os usuários do seed têm senhas fictícias |
| A API não sobe: erro de conexão com o banco | Confira o MySQL ligado e o `DB_URL`, o `DB_USERNAME` e o `DB_PASSWORD` no `backend/api/.env` |
| Abrigos calculados a partir do centro de São Paulo | O navegador negou a localização. Permita a localização para o site |
| O alerta crítico em tela cheia não aparece mais | Ele já foi dispensado nesse navegador. Para rever, apague a chave `safezone.alertasDispensados.<id do usuário>` no localStorage |
