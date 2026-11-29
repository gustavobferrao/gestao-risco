-- =====================================================================
-- 08 - SIMULAÇÃO COERENTE COM O CENTRO DAS CIDADES
-- ---------------------------------------------------------------------
-- O SafeZone mede tudo a partir do centro da cidade. Para a demonstração
-- fazer sentido, cada uma das 6 cidades ganha um risco perto do centro,
-- com um alerta ativo, e abrigos reais confirmados perto dele:
--   1. tira os 6 abrigos de teste com nome e endereço inventados (o ponto
--      deles não batia com o endereço, e a rota do Google Maps ia para
--      outro lugar);
--   2. cria os órgãos de Defesa Civil que faltam (Petrópolis, Nova
--      Friburgo e Teresópolis), marcados como simulação;
--   3. cria as áreas de risco perto do centro que faltam;
--   4. emite um alerta ativo de simulação em cada uma e encerra os alertas
--      de áreas fora do raio da cidade (em São Paulo, longe da Sé);
--   5. confirma como abrigo os 2 candidatos reais (OpenStreetMap) mais
--      perto de cada área, com capacidade simulada.
--
-- Os nomes e lugares são reais; os alertas, as capacidades e os dados dos
-- órgãos criados aqui são de simulação e dizem isso no próprio registro.
--
-- Rode depois do 07. Pode rodar de novo: o que já existe não é duplicado.
-- Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_08.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4; -- o arquivo é UTF-8 (acentos nos nomes)

-- Abrigo ativo precisa de capacidade e vagas; o telefone pode faltar
-- (os locais confirmados aqui não têm telefone na fonte).
ALTER TABLE abrigo DROP CHECK ck_abrigo_ativo_completo;
ALTER TABLE abrigo ADD CONSTRAINT ck_abrigo_ativo_completo CHECK (situacao = 'CANDIDATO' OR
    (capacidade_total IS NOT NULL AND vagas_disponiveis IS NOT NULL));

START TRANSACTION;

-- ---------------------------------------------------------------------
-- 1. ABRIGOS DE TESTE INVENTADOS
-- ---------------------------------------------------------------------
-- O vínculo com os órgãos (gestao_abrigo) sai em cascata.
DELETE FROM abrigo
WHERE codigo_fonte IS NULL
  AND nome IN ('Abrigo Escola Estadual Prof. Almeida', 'Abrigo Ginásio Municipal Central',
               'Abrigo CEU Vila Nova', 'Abrigo Clube Atlético Litoral',
               'Abrigo Escola Municipal Beira-Mar', 'Abrigo SESC Temporário');

-- ---------------------------------------------------------------------
-- 2. ÓRGÃOS QUE FALTAM (simulação)
-- ---------------------------------------------------------------------
-- CNPJ e telefone de mentira (o CNPJ é único, por isso termina em 1, 2, 3):
-- são de simulação, não dos órgãos reais.
INSERT INTO orgao_responsavel (nome, cnpj, telefone, fk_id_localidade)
SELECT o.nome, o.cnpj, '0000000000', l.id_localidade
FROM (SELECT '3303906' AS ibge, 'Defesa Civil de Petrópolis (simulação)' AS nome, '00000000000001' AS cnpj
      UNION ALL SELECT '3303401', 'Defesa Civil de Nova Friburgo (simulação)', '00000000000002'
      UNION ALL SELECT '3305802', 'Defesa Civil de Teresópolis (simulação)', '00000000000003') o
JOIN localidade l ON l.codigo_ibge = o.ibge
WHERE NOT EXISTS (SELECT 1 FROM orgao_responsavel x WHERE x.nome = o.nome);

-- ---------------------------------------------------------------------
-- 3. ÁREAS DE RISCO PERTO DO CENTRO
-- ---------------------------------------------------------------------
-- Petrópolis (Alto da Serra) e Guarujá (Morro do Engenho) já têm uma.
-- As outras são pontos conhecidos de alagamento ou deslizamento perto
-- do centro, com coordenada aproximada.
CREATE TEMPORARY TABLE area_centro (
    ibge CHAR(7) NOT NULL,
    nome VARCHAR(150) NOT NULL,
    descricao VARCHAR(500) NOT NULL,
    nivel VARCHAR(10) NOT NULL,
    populacao INT NOT NULL,
    latitude DECIMAL(9,6) NOT NULL,
    longitude DECIMAL(9,6) NOT NULL
);
INSERT INTO area_centro VALUES
    ('3550308', 'Várzea do Tamanduateí — Parque Dom Pedro II',
     'Baixada do Rio Tamanduateí, que alaga em chuva forte. Área de simulação, a 0,7 km da Praça da Sé.',
     'ALTO', 3500, -23.548400, -46.627900),
    ('3550704', 'Encosta do Itatinga',
     'Encosta ocupada acima do bairro Itatinga, com risco de deslizamento. Área de simulação, perto do centro.',
     'ALTO', 1200, -23.812500, -45.418000),
    ('3303401', 'Margem do Rio Bengalas — Centro',
     'Trecho do Rio Bengalas no centro, que transborda em chuva forte. Área de simulação.',
     'ALTO', 2500, -22.283000, -42.533000),
    ('3305802', 'Encosta do Rosário',
     'Encosta do bairro Rosário, perto do centro, com risco de deslizamento. Área de simulação.',
     'ALTO', 1800, -22.420500, -42.969000);

INSERT INTO area_risco (fk_id_localidade, nome, populacao_afetada, descricao, zona, nivel_risco, latitude, longitude)
SELECT l.id_localidade, c.nome, c.populacao, c.descricao, 'URBANA', c.nivel, c.latitude, c.longitude
FROM area_centro c
JOIN localidade l ON l.codigo_ibge = c.ibge
WHERE NOT EXISTS (SELECT 1 FROM area_risco a WHERE a.nome = c.nome);

DROP TEMPORARY TABLE area_centro;

-- ---------------------------------------------------------------------
-- 4. ALERTAS ATIVOS DE SIMULAÇÃO
-- ---------------------------------------------------------------------
CREATE TEMPORARY TABLE alerta_simulado (
    area VARCHAR(150) NOT NULL,
    orgao VARCHAR(150) NOT NULL,
    tipo VARCHAR(60) NOT NULL,
    severidade VARCHAR(10) NOT NULL
);
INSERT INTO alerta_simulado VALUES
    ('Alto da Serra', 'Defesa Civil de Petrópolis (simulação)', 'Risco de deslizamento (simulação)', 'CRITICO'),
    ('Margem do Rio Bengalas — Centro', 'Defesa Civil de Nova Friburgo (simulação)', 'Risco de inundação (simulação)', 'ALTO'),
    ('Encosta do Rosário', 'Defesa Civil de Teresópolis (simulação)', 'Risco de deslizamento (simulação)', 'ALTO'),
    ('Várzea do Tamanduateí — Parque Dom Pedro II', 'Defesa Civil Municipal de São Paulo', 'Alagamento (simulação)', 'ALTO'),
    ('Morro do Engenho', 'Defesa Civil Municipal do Guarujá', 'Risco de deslizamento (simulação)', 'CRITICO'),
    ('Encosta do Itatinga', 'Defesa Civil Municipal de São Sebastião', 'Risco de deslizamento (simulação)', 'ALTO');

-- um alerta por área; não duplica se o script rodar de novo
INSERT INTO alerta (fk_id_orgao, tipo, nivel_severidade, data_emissao, status_alerta)
SELECT o.id_orgao, s.tipo, s.severidade, NOW(), 'ATIVO'
FROM alerta_simulado s
JOIN orgao_responsavel o ON o.nome = s.orgao
JOIN area_risco a ON a.nome = s.area
WHERE NOT EXISTS (
    SELECT 1 FROM alerta al
    JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
    WHERE aar.fk_id_area_risco = a.id_area_risco AND al.tipo = s.tipo AND al.status_alerta = 'ATIVO');

-- liga cada alerta novo à sua área (alerta sem área ainda = o recém-criado)
INSERT INTO alerta_area_risco (fk_id_alerta, fk_id_area_risco)
SELECT al.id_alerta, a.id_area_risco
FROM alerta_simulado s
JOIN orgao_responsavel o ON o.nome = s.orgao
JOIN area_risco a ON a.nome = s.area
JOIN alerta al ON al.fk_id_orgao = o.id_orgao AND al.tipo = s.tipo AND al.status_alerta = 'ATIVO'
WHERE NOT EXISTS (SELECT 1 FROM alerta_area_risco x WHERE x.fk_id_alerta = al.id_alerta);

DROP TEMPORARY TABLE alerta_simulado;

-- Alertas ativos em áreas fora do raio da cidade (em São Paulo, as que
-- ficam a mais de 10 km da Sé, como Jardim Ângela e Tietê Leste) são
-- encerrados: lá não há abrigo cadastrado perto, e a rota sairia errada.
UPDATE alerta al
JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
JOIN localidade l ON l.id_localidade = ar.fk_id_localidade
SET al.status_alerta = 'ENCERRADO'
WHERE al.status_alerta = 'ATIVO'
  AND l.raio_abrigos_km IS NOT NULL
  AND ST_Distance_Sphere(point(ar.longitude, ar.latitude), point(l.longitude, l.latitude)) > l.raio_abrigos_km * 1000;

-- ---------------------------------------------------------------------
-- 5. ABRIGOS REAIS PERTO DE CADA ÁREA COM ALERTA
-- ---------------------------------------------------------------------
-- Cada área com alerta ativo fica com os 2 locais mais perto dela como
-- abrigo: os que ainda são candidatos viram abrigo, com capacidade
-- simulada (150 pessoas, 120 vagas livres). Abrigos já ativos contam na
-- conta, então rodar de novo não confirma mais nenhum. Escolas de
-- educação infantil ficam de fora (pequenas demais para abrigo).
UPDATE abrigo ab
JOIN (
    SELECT id_abrigo FROM (
        SELECT b.id_abrigo, b.situacao,
               ROW_NUMBER() OVER (PARTITION BY ar.id_area_risco
                   ORDER BY ST_Distance_Sphere(point(b.longitude, b.latitude), point(ar.longitude, ar.latitude))) AS ordem
        FROM area_risco ar
        JOIN alerta_area_risco aar ON aar.fk_id_area_risco = ar.id_area_risco
        JOIN alerta al ON al.id_alerta = aar.fk_id_alerta AND al.status_alerta = 'ATIVO'
        JOIN abrigo b ON b.fk_id_localidade = ar.fk_id_localidade
        WHERE ar.latitude IS NOT NULL
          AND b.nome NOT LIKE '%Infantil%'
    ) perto
    WHERE perto.ordem <= 2 AND perto.situacao = 'CANDIDATO'
) escolhidos ON escolhidos.id_abrigo = ab.id_abrigo
SET ab.situacao = 'ATIVO',
    ab.capacidade_total = 150,
    ab.vagas_disponiveis = 120,
    ab.fonte = 'OpenStreetMap (capacidade simulada)';

COMMIT;

-- ---------------------------------------------------------------------
-- 6. CONFERÊNCIA
-- ---------------------------------------------------------------------
-- por cidade: alerta ativo, área e o abrigo ativo mais perto dela
SELECT l.nome AS cidade, ar.nome AS area, al.tipo AS alerta, al.nivel_severidade,
    round(ST_Distance_Sphere(point(ar.longitude, ar.latitude), point(l.longitude, l.latitude)) / 1000, 1) AS area_km_do_centro,
    (SELECT b.nome FROM abrigo b
      WHERE b.fk_id_localidade = l.id_localidade AND b.situacao = 'ATIVO'
      ORDER BY ST_Distance_Sphere(point(b.longitude, b.latitude), point(ar.longitude, ar.latitude)) LIMIT 1) AS abrigo_mais_perto
FROM alerta al
JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
JOIN localidade l ON l.id_localidade = ar.fk_id_localidade
WHERE al.status_alerta = 'ATIVO'
ORDER BY l.uf, l.nome;
