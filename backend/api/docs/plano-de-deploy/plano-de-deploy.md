# SafeZone — Plano de deploy (Vercel + Render + TiDB Cloud)

Atualizado em 01/12/2026.

## Resumo

Dá para publicar o SafeZone de graça com Vercel (front), Render (API) e TiDB Cloud Starter (banco), mas só depois de 6 ajustes de código. Os ajustes estão listados na Fase 1 e foram aplicados na branch `deploy/tidb-render-vercel` em 01/12/2026.

O que impede o deploy hoje:

- **O TiDB não roda parte do SQL do projeto.** Ele não tem triggers, stored procedures nem funções geográficas. A API usa `ST_Distance_Sphere` em 3 consultas, então abrigos próximos, abrigos da cidade e o vínculo do SOS com a área de risco dariam erro.
- ~~**A branch `main` está desatualizada.**~~ Resolvido: o merge do PR #9 levou a `develop` para a `main`.
- **A API precisa de um Dockerfile.** O Render não tem runtime nativo para Java.

Ordem de execução: Fase 0 (repositório) → Fase 1 (código) → Fase 2 (banco) → Fase 3 (API) → Fase 4 (front) → Fase 5 (integração). O banco vem antes da API porque a API precisa conectar nele para subir.

## Arquitetura

```mermaid
flowchart LR
    GH["GitHub · branch main"] -- "deploy automático a cada push" --> V
    GH -- "deploy automático a cada push" --> R
    N["Navegador do usuário"] -- "carrega as páginas" --> V["Vercel · front-end<br/>Next.js, pasta frontend/<br/>NEXT_PUBLIC_API_URL"]
    N -- "chamadas /api (CORS)" --> R["Render · API<br/>Spring Boot via Docker<br/>pasta backend/api<br/>variáveis DB_* e CORS"]
    R -- "TLS :4000" --> T["TiDB Cloud Starter<br/>banco gestao_riscos<br/>sem triggers e procedures"]
```

O site da Vercel só entrega as páginas: quem chama a API é o navegador, por isso a URL da Vercel precisa estar no CORS da API. A senha do banco fica apenas no Render.

## Diagnóstico

A análise cobriu os 11 scripts de `database/`, a API Spring Boot e o front, comparados com a branch `develop` do GitHub. Itens em ordem de gravidade:

| # | Problema | Onde | O que acontece | Ação |
| --- | --- | --- | --- | --- |
| 1 | `ST_Distance_Sphere` e `POINT()` não existem no TiDB | `AbrigoRepository` (2 consultas), `AreaRiscoRepository.maisProxima` | `GET /api/abrigos`, `GET /api/abrigos/proximos` e a criação de SOS com coordenadas dão erro 500 | Trocar pela fórmula de Haversine em SQL comum, que roda no MySQL e no TiDB |
| 2 | 22 triggers e 13 procedures não existem no TiDB | `12_views_triggers_procedures.sql` | O script falha. A API não depende deles: o próprio script diz que as regras repetem as dos services | Não rodar no TiDB. Perde-se a tabela de auditoria automática e a validação dentro do banco |
| 3 | 2 views usam `ST_Distance_Sphere` | `vw_ocupacao_abrigos`, `vw_areas_risco_resumo` (script 12) | Falham ao criar | Versão TiDB das views com Haversine, ou deixá-las de fora (a API não usa views) |
| 4 | `ADD COLUMN ... AUTO_INCREMENT` não é aceito no TiDB | `03_ajustes_mvp.sql`, item 3 | O script 03 para no meio | Não rodar os scripts um a um: importar um dump do banco local já pronto (Fase 2) |
| 5 | ~~`main` desatualizada~~ | GitHub | Resolvido no PR #9 | Nenhuma |
| 6 | Render não tem Java nativo | `backend/api` | Sem Dockerfile não há deploy | Criar `Dockerfile` e `.dockerignore` |
| 7 | `mvnw` sem permissão de execução no Git (modo 100644) | `backend/api/mvnw` | Build no Docker falha com "Permission denied" | Chamar `sh ./mvnw` no Dockerfile |
| 8 | Teste `contextLoads` precisa de banco | `ApiApplicationTests` | Build no Docker falha se rodar os testes | Empacotar com `-DskipTests` |
| 9 | Porta fixa 8080 | `application.yaml` | O Render informa a porta pela variável `PORT` | `server.port: ${PORT:8080}` |
| 10 | `ddl-auto: update` | `application.yaml` | O Hibernate altera tabelas do banco de produção sozinho | Tornar configurável e usar `none` em produção |
| 11 | CHECK constraints ignoradas por padrão no TiDB | Todos os `CREATE TABLE` | Regras como CPF com 11 dígitos não são checadas pelo banco | Tentar ativar `tidb_enable_check_constraint`; senão ficam só na API |
| 12 | Trigger preenchia a cidade do "Estou seguro" | `AvisoSeguroService` | Aviso enviado só com o id do alerta fica sem cidade e não aparece para o agente | Opcional: repetir o mesmo preenchimento no service |

O que **não** é problema: o TiDB aceita a collation `utf8mb4_0900_ai_ci` (desde a versão 7.4), chaves estrangeiras, `JSON`, `REGEXP_LIKE`, `SELECT ... FOR UPDATE` e funções de janela. Os seeds usam ids fixos, então o fato de o TiDB não gerar ids sequenciais não quebra nada.

Risco fora do escopo do deploy: a API identifica o usuário só pelo cabeçalho `X-Usuario-Id`. Com URL pública, qualquer pessoa pode agir como outro usuário, inclusive como agente. Serve para demonstração, não para uso real.

## Fase 0: preparar o repositório

Vercel e Render vão publicar a branch `main`, então ela precisa receber o código da `develop` antes do primeiro deploy.

1. Confirme que não há nada pendente na sua pasta: `git status` deve mostrar a árvore limpa.
2. Crie uma branch para os ajustes de deploy: `git checkout main && git pull && git checkout -b deploy/tidb-render-vercel` (feito; a `main` já tem tudo da `develop`).
3. Depois da Fase 1, abra um pull request `deploy/tidb-render-vercel` → `develop` e, em seguida, `develop` → `main`.
4. O repositório `gustavobferrao/gestao-risco` é **público**. Os arquivos `.env` já estão no `.gitignore` e nenhum foi commitado; mantenha as credenciais do TiDB só no painel do Render.

## Fase 1: mudanças de código

São 6 mudanças obrigatórias e 2 opcionais. Todas continuam funcionando com o MySQL local, então o desenvolvimento na sua máquina não muda.

**Situação:** as 6 obrigatórias foram aplicadas e testadas contra o MySQL local (consultas novas com o mesmo resultado das antigas, 274 testes passando, API subindo com `PORT` e `JPA_DDL_AUTO=none`). O script do item 5 é `database/tidb/01_auditoria_views.sql`. Falta testar a imagem Docker, que precisa do Docker Desktop ligado.

1. **Distância sem funções geográficas** (`AbrigoRepository`, `AreaRiscoRepository`). Trocar cada `ST_Distance_Sphere(point(lng1, lat1), point(lng2, lat2))` pela fórmula de Haversine, com o mesmo raio da Terra que o MySQL usa (6.370.986 m), para os resultados não mudarem:

    ```sql
    6370986 * 2 * ASIN(LEAST(1, SQRT(
        POWER(SIN(RADIANS(:lat - a.latitude) / 2), 2)
      + COS(RADIANS(a.latitude)) * COS(RADIANS(:lat))
      * POWER(SIN(RADIANS(:lng - a.longitude) / 2), 2))))
    ```

2. **Dockerfile** novo em `backend/api/`, em dois estágios (compila com JDK 21, roda com JRE 21) e memória ajustada aos 512 MB do Render gratuito:

    ```dockerfile
    FROM eclipse-temurin:21-jdk AS build
    WORKDIR /app
    COPY . .
    RUN sh ./mvnw -q -DskipTests package

    FROM eclipse-temurin:21-jre
    WORKDIR /app
    COPY --from=build /app/target/*.jar app.jar
    ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k"
    EXPOSE 8080
    ENTRYPOINT ["java", "-jar", "/app/app.jar"]
    ```

3. **`.dockerignore`** em `backend/api/` com `target/`, `.env` e `.idea/`, para não levar build antigo nem segredos para a imagem.
4. **`application.yaml`**: `server.port: ${PORT:8080}`, `ddl-auto: ${JPA_DDL_AUTO:update}` (em produção, `none`) e pool de conexões pequeno (`spring.datasource.hikari.maximum-pool-size: ${DB_POOL_SIZE:5}`), adequado ao plano gratuito do TiDB.
5. **Pasta `database/tidb/`** com um script só para o TiDB: tabela `auditoria` e as 12 views, sendo as 2 com distância reescritas com Haversine. Sem triggers e procedures.
6. **README e `.env.example`**: seção "Deploy" com este passo a passo e as variáveis de produção.
7. *Opcional:* em `AvisoSeguroService`, preencher a cidade pelo alerta e, se faltar, pelo endereço do morador, como o trigger fazia.
8. *Opcional:* trocar a fonte Inter do Google por `next/font/local`. Não é necessário na Vercel; só evita falha de build em redes que bloqueiam o Google Fonts.

Depois de aplicar, rodar `mvnw test` e `pnpm build` localmente antes do pull request.

## Fase 2: banco no TiDB Cloud

O caminho mais seguro é copiar o banco local, onde os scripts já rodaram, em vez de rodar os scripts no TiDB. Assim o problema do `AUTO_INCREMENT` no script 03 não aparece.

1. Crie uma conta em tidbcloud.com e uma instância **Starter** (gratuita, sem cartão). Escolha a região AWS mais próxima da região que você vai usar no Render (ex.: `us-east-1` com Render em Virginia).
2. Na instância, clique em **Connect** e gere a senha. Anote host, porta `4000` e usuário no formato `<prefixo>.root`. Guarde a senha: ela só aparece uma vez.
3. Conecte pelo comando que o próprio painel Connect gera (mysql CLI, DBeaver ou Workbench, sempre com SSL) e rode:

    ```sql
    SET GLOBAL tidb_enable_check_constraint = ON;  -- se recusar, siga sem
    CREATE DATABASE gestao_riscos;
    ```

4. No seu computador, gere o dump do banco local **sem triggers, procedures e views** (procedures já ficam de fora por padrão):

    ```shell
    mysqldump -u root -p --no-tablespaces --skip-triggers --set-gtid-purged=OFF --default-character-set=utf8mb4 --ignore-table=gestao_riscos.vw_painel_cidade --ignore-table=gestao_riscos.vw_alertas_ativos --ignore-table=gestao_riscos.vw_fila_pedidos_ajuda --ignore-table=gestao_riscos.vw_ocupacao_abrigos --ignore-table=gestao_riscos.vw_abrigos_por_cidade --ignore-table=gestao_riscos.vw_historico_desastres_cidade --ignore-table=gestao_riscos.vw_historico_desastres_ano --ignore-table=gestao_riscos.vw_desempenho_atendimento --ignore-table=gestao_riscos.vw_areas_risco_resumo --ignore-table=gestao_riscos.vw_moradores_por_cidade --ignore-table=gestao_riscos.vw_atividade_orgaos --ignore-table=gestao_riscos.vw_auditoria_recente gestao_riscos > safezone_tidb.sql
    ```

5. Importe o arquivo no TiDB, usando o host e o usuário do passo 2 e o certificado indicado no painel Connect:

    ```shell
    mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY --ssl-ca=<caminho do CA> -D gestao_riscos < safezone_tidb.sql
    ```

6. Rode o script `database/tidb/` da Fase 1 (tabela de auditoria e views).
7. Confira: `SELECT COUNT(*) FROM localidade;` e `SELECT COUNT(*) FROM abrigo;` devem dar os mesmos números do banco local.

Para a API, a URL de conexão fica assim (vai para o Render na Fase 3):

```
jdbc:mysql://<host>:4000/gestao_riscos?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3
```

## Fase 3: API no Render

A API sobe como Web Service do tipo Docker, apontando para a pasta `backend/api`.

1. Em render.com, entre com o GitHub e clique em **New → Web Service**. Selecione `gustavobferrao/gestao-risco`.
2. Preencha:

    | Campo | Valor |
    | --- | --- |
    | Name | `safezone-api` (vira `safezone-api.onrender.com`) |
    | Region | a mesma região do TiDB, ou a mais próxima (ex.: Virginia) |
    | Branch | `main` |
    | Root Directory | `backend/api` |
    | Language | Docker |
    | Dockerfile Path | `./Dockerfile` |
    | Instance Type | Free |

3. Em **Environment Variables**, cadastre:

    | Variável | Valor |
    | --- | --- |
    | `DB_URL` | a URL `jdbc:mysql://...` da Fase 2 |
    | `DB_USERNAME` | `<prefixo>.root` |
    | `DB_PASSWORD` | a senha gerada no TiDB |
    | `JPA_DDL_AUTO` | `none` |
    | `DB_POOL_SIZE` | `5` |
    | `CORS_ALLOWED_ORIGINS` | por enquanto `http://localhost:3000`; troca na Fase 5 |

4. Clique em **Deploy Web Service** e acompanhe o log. O primeiro build baixa o Maven e as dependências e pode passar de 5 minutos.
5. O deploy deu certo quando o log mostra `Started ApiApplication` e o endereço `https://safezone-api.onrender.com/swagger-ui/index.html` abre a documentação da API.
6. Teste uma rota que usa o banco, por exemplo `GET /api/localidades`, direto no navegador.

Se o log mostrar erro de conexão com o banco, confira as três variáveis `DB_*` e se a URL tem `sslMode=VERIFY_IDENTITY`. O TiDB Starter só aceita conexão com TLS.

## Fase 4: front na Vercel

O front só precisa saber o endereço da API, e esse endereço entra no código na hora do build. Por isso a API sobe antes.

1. Em vercel.com, entre com o GitHub e clique em **Add New → Project**. Importe `gustavobferrao/gestao-risco`.
2. Preencha:

    | Campo | Valor |
    | --- | --- |
    | Root Directory | `frontend` |
    | Framework Preset | Next.js (detectado sozinho) |
    | Build / Install Command | deixar o padrão (a Vercel usa pnpm por causa do `pnpm-lock.yaml`) |
    | Production Branch | `main` |

3. Em **Environment Variables**, cadastre `NEXT_PUBLIC_API_URL` = `https://safezone-api.onrender.com`, sem barra no final.
4. Clique em **Deploy**. Ao terminar, a Vercel mostra o endereço público, algo como `https://gestao-risco.vercel.app`.

Se o build reclamar da versão do pnpm (o projeto pede a 12.3.4 no `package.json`), adicione a variável `ENABLE_EXPERIMENTAL_COREPACK` = `1` e faça o redeploy. Se um dia a URL da API mudar, troque `NEXT_PUBLIC_API_URL` e faça um redeploy: só salvar a variável não basta.

## Fase 5: integrar e testar

A última ligação é liberar o endereço da Vercel no CORS da API; sem isso o navegador bloqueia todas as chamadas.

1. No Render, troque `CORS_ALLOWED_ORIGINS` pelo endereço da Vercel, sem barra no final (ex.: `https://gestao-risco.vercel.app`). Para manter o teste local, separe por vírgula: `https://gestao-risco.vercel.app,http://localhost:3000`. Salvar a variável reinicia a API.
2. Antes de abrir o site, acesse a URL da API uma vez para acordá-la. Depois de 15 minutos parada ela dorme, e o primeiro acesso demora cerca de um minuto.
3. Abra o site com o DevTools aberto (F12, aba Console) e faça o roteiro:

    - [ ] Login como agente (`ana.souza@example.com`) e como cidadão (`carla.ribeiro@example.com`), com as senhas do script 04
    - [ ] Mapa de áreas de risco carrega
    - [ ] Abrigos próximos e abrigos da cidade mostram distâncias (valida a troca do `ST_Distance_Sphere`)
    - [ ] Pedido de SOS com localização é criado e aparece na fila do agente
    - [ ] Agente emite e encerra um alerta
    - [ ] "Estou seguro" aparece para o agente
    - [ ] Busca de CEP (ViaCEP) e previsão do tempo (INMET) respondem
    - [ ] Console sem erros de CORS

4. Terminados os testes, **troque as senhas dos dois usuários de teste** ou desative essas contas. As senhas estão no script 04, que é público no GitHub, e o próprio script avisa para não usá-lo em produção.

Erro de CORS no console quase sempre é diferença de uma letra entre a origem do site e o valor de `CORS_ALLOWED_ORIGINS`: `https` versus `http`, barra no final ou outro subdomínio.

## Fluxo para os ajustes finais

Depois do primeiro deploy, cada merge na `main` publica front e API sozinhos; o banco é a única parte que muda à mão.

1. Trabalhe na `develop` (ou em branches que saem dela), testando com o MySQL local como hoje.
2. A cada push fora da `main`, a Vercel cria um **preview** com URL própria. O preview chama a API de produção; para ele funcionar, inclua a URL do preview em `CORS_ALLOWED_ORIGINS` ou teste só o visual.
3. Quando estiver pronto, faça o merge `develop` → `main`. Vercel e Render publicam em seguida.
4. Mudou tabela ou coluna? Como a produção usa `JPA_DDL_AUTO=none`, escreva o `ALTER TABLE` num script em `database/tidb/` e rode no TiDB **antes** do merge. Lembre que o TiDB não aceita adicionar coluna `AUTO_INCREMENT` em tabela existente.
5. Se algo quebrar, Render e Vercel permitem voltar a um deploy anterior pelo histórico de deploys de cada painel.

## Limites do plano gratuito e riscos

| Plataforma | Limite | Efeito no SafeZone |
| --- | --- | --- |
| Render Free | 512 MB de RAM e 0,1 CPU | Spring Boot sobe devagar; a primeira resposta após dormir pode passar de 1 minuto |
| Render Free | Dorme após 15 min sem tráfego; 750 h/mês por workspace | Bom para demonstração; ruim para um sistema de alerta real |
| TiDB Starter | 5 GiB de dados e 50 milhões de RUs por mês, por instância | Se esgotar, o TiDB recusa novas conexões até o mês seguinte |
| Vercel Hobby | Só uso pessoal e não comercial | Ok para projeto acadêmico ou portfólio; uso por órgão ou empresa exige o plano Pro |

Riscos que continuam após o deploy:

- **Autenticação fraca:** o cabeçalho `X-Usuario-Id` pode ser forjado. O próximo passo natural é JWT, que o próprio `client.js` já prevê.
- **Sem auditoria no banco:** os triggers que gravavam a tabela `auditoria` não existem no TiDB.
- **Senhas de teste públicas:** ver o passo 4 da Fase 5.
- **Mapa:** o front usa os blocos públicos do OpenStreetMap, que não são para uso intenso. Com tráfego real, configure `NEXT_PUBLIC_MAP_TILES_URL` com outro provedor.

## Fontes

- [TiDB: compatibilidade com MySQL](https://docs.pingcap.com/tidb/stable/mysql-compatibility/) (sem triggers, procedures e funções geográficas)
- [TiDB: ADD COLUMN](https://docs.pingcap.com/tidb/dev/sql-statement-add-column/) e [AUTO_INCREMENT](https://docs.pingcap.com/tidb/dev/mysql-compatibility/)
- [TiDB: CHECK constraints](https://docs.pingcap.com/tidb/dev/constraints/) e [chaves estrangeiras](https://docs.pingcap.com/tidb/dev/foreign-key/)
- [TiDB 7.4: suporte a utf8mb4_0900_ai_ci](https://docs.pingcap.com/tidb/v8.3/release-7.4.0)
- [TiDB Cloud Starter: cotas gratuitas](https://docs.pingcap.com/tidbcloud/serverless-faqs/) e [planos](https://docs.pingcap.com/tidbcloud/select-cluster-tier)
- [TiDB: Spring Boot com TLS](https://docs.pingcap.com/tidb/v7.0/dev-guide-sample-application-spring-boot)
- [Render: Docker e runtimes nativos](https://render.com/docs/docker)
- [Render: tipos de instância](https://render.com/docs/compute-plans.md) e [FAQ do plano gratuito](https://render.com/docs/faq)
- [Vercel: regras de uso justo do Hobby](https://vercel.com/docs/v2/platform/fair-use-policy)
