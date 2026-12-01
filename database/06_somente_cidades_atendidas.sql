-- =====================================================================
-- 06 - SOMENTE AS CIDADES ATENDIDAS
-- ---------------------------------------------------------------------
-- O SafeZone passa a trabalhar só com as 6 cidades atendidas:
--   RJ: Petrópolis, Nova Friburgo, Teresópolis
--   SP: São Paulo, Guarujá, São Sebastião
-- Este script apaga tudo o que é de outras cidades: pedidos de ajuda
-- (chamados), alertas, ocorrências, áreas de risco, abrigos, órgãos e as
-- próprias cidades. Usuários, consentimentos e o catálogo de tipos de
-- evento climático ficam.
--
-- ATENÇÃO: a exclusão não tem volta. Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_06.sql
--
-- Rode UMA vez, depois de Gestão_risco.sql, 03, 04 e 05.
-- O critério é a cidade, não o id: registros criados depois dos scripts
-- de teste também são tratados.
--
-- O que o script não consegue ligar a uma cidade NÃO é apagado: aparece
-- na conferência final ("para revisar") para decisão manual.
--
-- Resultado esperado com os dados de teste dos scripts 01 a 05:
--   saem 6 cidades, 5 áreas de risco, 5 ocorrências, 4 abrigos, 5 alertas,
--   5 pedidos de ajuda e 5 órgãos (Defesa Civil de Santos e de Ubatuba,
--   Coordenadoria Estadual de Defesa Civil, Corpo de Bombeiros — Comando
--   Regional e Centro de Monitoramento de Desastres).
-- =====================================================================
USE gestao_riscos;

-- ---------------------------------------------------------------------
-- 1. ABRIGO e ÓRGÃO ganham a cidade (antes não tinham)
-- ---------------------------------------------------------------------
-- DDL fica fora da transação: no MySQL, ALTER TABLE confirma sozinho.
ALTER TABLE abrigo
    ADD COLUMN fk_id_localidade INT NULL COMMENT 'Cidade do abrigo' AFTER cep,
    ADD CONSTRAINT fk_abrigo_localidade FOREIGN KEY (fk_id_localidade)
        REFERENCES localidade (id_localidade) ON UPDATE CASCADE ON DELETE RESTRICT;

ALTER TABLE orgao_responsavel
    ADD COLUMN fk_id_localidade INT NULL COMMENT 'Cidade de atuação do órgão' AFTER telefone,
    ADD CONSTRAINT fk_orgao_localidade FOREIGN KEY (fk_id_localidade)
        REFERENCES localidade (id_localidade) ON UPDATE CASCADE ON DELETE RESTRICT;

-- Faixas de CEP dos municípios (Correios). Servem só para achar a cidade
-- dos abrigos, que até aqui guardavam apenas o CEP. Um CEP fora de todas
-- as faixas deixa o abrigo sem cidade: ele não é apagado, vai para revisão.
CREATE TEMPORARY TABLE faixa_cep (
    codigo_ibge CHAR(7) NOT NULL,
    cep_inicio CHAR(8) NOT NULL,
    cep_fim CHAR(8) NOT NULL
);
INSERT INTO faixa_cep (codigo_ibge, cep_inicio, cep_fim) VALUES
    ('3550308', '01000000', '05999999'), -- São Paulo
    ('3550308', '08000000', '08499999'), -- São Paulo (zona leste)
    ('3518701', '11400000', '11499999'), -- Guarujá
    ('3550704', '11600000', '11629999'), -- São Sebastião
    ('3303906', '25600000', '25779999'), -- Petrópolis
    ('3303401', '28600000', '28639999'), -- Nova Friburgo
    ('3305802', '25950000', '25999999'), -- Teresópolis
    ('3548500', '11000000', '11249999'), -- Santos
    ('3513504', '11500000', '11599999'), -- Cubatão
    ('3555406', '11680000', '11699999'), -- Ubatuba
    ('3516408', '07800000', '07899999'), -- Franco da Rocha
    ('4202404', '89000000', '89099999'), -- Blumenau
    ('4314902', '90000000', '91999999'); -- Porto Alegre

UPDATE abrigo a
JOIN faixa_cep f ON a.cep BETWEEN f.cep_inicio AND f.cep_fim
JOIN localidade l ON l.codigo_ibge = f.codigo_ibge
SET a.fk_id_localidade = l.id_localidade
WHERE a.fk_id_localidade IS NULL;

-- ---------------------------------------------------------------------
-- 2. CONFERÊNCIA ANTES
-- ---------------------------------------------------------------------
SELECT 'antes' AS momento,
    (SELECT COUNT(*) FROM localidade)        AS cidades,
    (SELECT COUNT(*) FROM area_risco)        AS areas_risco,
    (SELECT COUNT(*) FROM evento_area_risco) AS ocorrencias,
    (SELECT COUNT(*) FROM abrigo)            AS abrigos,
    (SELECT COUNT(*) FROM orgao_responsavel) AS orgaos,
    (SELECT COUNT(*) FROM alerta)            AS alertas,
    (SELECT COUNT(*) FROM pedido_ajuda)      AS pedidos_ajuda;

START TRANSACTION;

-- áreas de risco fora das cidades atendidas: base para quase tudo abaixo
CREATE TEMPORARY TABLE area_fora (id_area_risco INT PRIMARY KEY);
INSERT INTO area_fora
SELECT a.id_area_risco
FROM area_risco a
JOIN localidade l ON l.id_localidade = a.fk_id_localidade
WHERE l.atendida = FALSE;

-- ---------------------------------------------------------------------
-- 3. PEDIDOS DE AJUDA (chamados) das áreas que saem
-- ---------------------------------------------------------------------
-- a chave para área de risco é RESTRICT: os pedidos saem antes das áreas
DELETE p FROM pedido_ajuda p
JOIN area_fora f ON f.id_area_risco = p.fk_id_area_risco;

-- ---------------------------------------------------------------------
-- 4. ALERTAS
-- ---------------------------------------------------------------------
-- tira o vínculo com as áreas que saem; o alerta que fica sem nenhuma
-- área (inclusive o que já não tinha) não é de nenhuma cidade atendida
DELETE aar FROM alerta_area_risco aar
JOIN area_fora f ON f.id_area_risco = aar.fk_id_area_risco;

DELETE al FROM alerta al
WHERE NOT EXISTS (SELECT 1 FROM alerta_area_risco aar WHERE aar.fk_id_alerta = al.id_alerta);

-- ---------------------------------------------------------------------
-- 5. ÁREAS DE RISCO (ocorrências e endereços da área saem em cascata)
-- ---------------------------------------------------------------------
DELETE a FROM area_risco a
JOIN area_fora f ON f.id_area_risco = a.id_area_risco;

-- ---------------------------------------------------------------------
-- 6. ABRIGOS de outras cidades (vínculo com órgãos sai em cascata)
-- ---------------------------------------------------------------------
DELETE a FROM abrigo a
JOIN localidade l ON l.id_localidade = a.fk_id_localidade
WHERE l.atendida = FALSE;

-- ---------------------------------------------------------------------
-- 7. ÓRGÃOS
-- ---------------------------------------------------------------------
-- cidade do órgão = a dos abrigos que ele gerencia ou, se não tiver
-- abrigo, a das áreas dos alertas que ele emitiu
UPDATE orgao_responsavel o
SET o.fk_id_localidade = COALESCE(
    (SELECT MIN(a.fk_id_localidade)
       FROM gestao_abrigo g JOIN abrigo a ON a.id_abrigo = g.fk_id_abrigo
      WHERE g.fk_id_orgao = o.id_orgao),
    (SELECT MIN(ar.fk_id_localidade)
       FROM alerta al
       JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
       JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
      WHERE al.fk_id_orgao = o.id_orgao))
WHERE o.fk_id_localidade IS NULL;

-- sai o órgão sem nada nas cidades atendidas: sem abrigo, sem alerta e
-- sem agente. Órgão com agente cadastrado fica e vai para revisão.
DELETE o FROM orgao_responsavel o
WHERE o.fk_id_localidade IS NULL
  AND NOT EXISTS (SELECT 1 FROM gestao_abrigo g WHERE g.fk_id_orgao = o.id_orgao)
  AND NOT EXISTS (SELECT 1 FROM alerta al WHERE al.fk_id_orgao = o.id_orgao)
  AND NOT EXISTS (SELECT 1 FROM usuario u WHERE u.fk_id_orgao = o.id_orgao);

-- ---------------------------------------------------------------------
-- 8. CIDADES fora do escopo
-- ---------------------------------------------------------------------
-- endereços de usuário e áreas já só apontam para cidades atendidas;
-- abrigo sem cidade (NULL) não impede a exclusão
DELETE FROM localidade WHERE atendida = FALSE;

COMMIT;

DROP TEMPORARY TABLE area_fora;
DROP TEMPORARY TABLE faixa_cep;

-- ---------------------------------------------------------------------
-- 9. CONFERÊNCIA DEPOIS
-- ---------------------------------------------------------------------
SELECT 'depois' AS momento,
    (SELECT COUNT(*) FROM localidade)        AS cidades,
    (SELECT COUNT(*) FROM area_risco)        AS areas_risco,
    (SELECT COUNT(*) FROM evento_area_risco) AS ocorrencias,
    (SELECT COUNT(*) FROM abrigo)            AS abrigos,
    (SELECT COUNT(*) FROM orgao_responsavel) AS orgaos,
    (SELECT COUNT(*) FROM alerta)            AS alertas,
    (SELECT COUNT(*) FROM pedido_ajuda)      AS pedidos_ajuda;

-- o que ficou por cidade
SELECT l.nome AS cidade, l.uf,
    (SELECT COUNT(*) FROM area_risco a WHERE a.fk_id_localidade = l.id_localidade)        AS areas_risco,
    (SELECT COUNT(*) FROM abrigo a WHERE a.fk_id_localidade = l.id_localidade)            AS abrigos,
    (SELECT COUNT(*) FROM orgao_responsavel o WHERE o.fk_id_localidade = l.id_localidade) AS orgaos
FROM localidade l
ORDER BY l.uf, l.nome;

-- para revisar: registros que o script não conseguiu ligar a uma cidade
SELECT 'abrigo sem cidade' AS revisar, id_abrigo AS id, nome, cep AS detalhe
FROM abrigo WHERE fk_id_localidade IS NULL
UNION ALL
SELECT 'órgão sem cidade', id_orgao, nome, 'tem agente cadastrado'
FROM orgao_responsavel WHERE fk_id_localidade IS NULL;
