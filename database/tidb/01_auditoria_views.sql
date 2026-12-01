-- =====================================================================
-- TiDB 01 - TABELA DE AUDITORIA E VIEWS DE RELATÓRIO
-- ---------------------------------------------------------------------
-- Versão do script 12 para o TiDB Cloud (produção). Fica de fora tudo
-- o que o TiDB não tem:
--   * triggers e stored procedures (as regras continuam nos services
--     da API; a tabela auditoria existe, mas nada grava nela sozinho);
--   * ST_Distance_Sphere e POINT: as views vw_ocupacao_abrigos e
--     vw_areas_risco_resumo usam a fórmula de Haversine com o mesmo raio
--     da Terra do MySQL (6.370.986 m), então o resultado não muda.
--
-- Também roda no MySQL. Rode depois de importar o dump (Fase 2 do plano
-- de deploy). Pode rodar de novo: as views são recriadas e a tabela de
-- auditoria não é apagada.
--   mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY \
--         --ssl-ca=<CA> gestao_riscos < 01_auditoria_views.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

-- =====================================================================
-- 1. TABELA DE AUDITORIA
-- =====================================================================
CREATE TABLE IF NOT EXISTS auditoria (
    id_auditoria BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Identificador do registro de auditoria',
    tabela VARCHAR(40) NOT NULL COMMENT 'Tabela alterada',
    id_registro INT NOT NULL COMMENT 'Chave do registro alterado',
    operacao VARCHAR(6) NOT NULL COMMENT 'INSERT, UPDATE ou DELETE',
    resumo VARCHAR(255) NULL COMMENT 'Descrição curta da mudança (ex.: status ABERTO -> EM_ATENDIMENTO)',
    dados_antes JSON NULL COMMENT 'Valores antes da mudança (NULL no INSERT)',
    dados_depois JSON NULL COMMENT 'Valores depois da mudança (NULL no DELETE)',
    id_usuario_app INT NULL COMMENT 'Usuário do SafeZone (@id_usuario_app); sem FK para não perder o histórico',
    usuario_bd VARCHAR(288) NOT NULL COMMENT 'Usuário da conexão com o banco (USER())',
    data_hora DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'Quando aconteceu',
    CONSTRAINT pk_auditoria PRIMARY KEY (id_auditoria),
    CONSTRAINT ck_auditoria_operacao CHECK (operacao IN ('INSERT', 'UPDATE', 'DELETE')),
    INDEX ix_auditoria_registro (tabela, id_registro),
    INDEX ix_auditoria_data (data_hora)
) ENGINE = InnoDB COMMENT = 'Trilha de auditoria preenchida pelos triggers';


-- =====================================================================
-- 2. VIEWS PARA RELATÓRIOS
-- =====================================================================

-- ---------------------------------------------------------------------
-- vw_painel_cidade: um retrato de cada cidade atendida (painel do agente)
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_painel_cidade AS
SELECT
    l.id_localidade,
    l.nome AS cidade,
    l.uf,
    l.codigo_ibge,
    l.populacao,
    (SELECT COUNT(*) FROM area_risco a
      WHERE a.fk_id_localidade = l.id_localidade) AS areas_risco,
    (SELECT COUNT(*) FROM area_risco a
      WHERE a.fk_id_localidade = l.id_localidade AND a.nivel_risco = 'ALTO') AS areas_risco_alto,
    (SELECT COUNT(DISTINCT al.id_alerta)
       FROM alerta al
       JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
       JOIN area_risco a ON a.id_area_risco = aar.fk_id_area_risco
      WHERE a.fk_id_localidade = l.id_localidade AND al.status_alerta = 'ATIVO') AS alertas_ativos,
    (SELECT COUNT(DISTINCT al.id_alerta)
       FROM alerta al
       JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
       JOIN area_risco a ON a.id_area_risco = aar.fk_id_area_risco
      WHERE a.fk_id_localidade = l.id_localidade AND al.status_alerta = 'ATIVO'
        AND al.nivel_severidade = 'CRITICO') AS alertas_criticos_ativos,
    (SELECT COUNT(*) FROM pedido_ajuda p
      WHERE p.fk_id_localidade = l.id_localidade AND p.status = 'ABERTO') AS pedidos_abertos,
    (SELECT COUNT(*) FROM pedido_ajuda p
      WHERE p.fk_id_localidade = l.id_localidade AND p.status = 'EM_ATENDIMENTO') AS pedidos_em_atendimento,
    (SELECT COUNT(*) FROM abrigo b
      WHERE b.fk_id_localidade = l.id_localidade AND b.situacao = 'ATIVO') AS abrigos_ativos,
    (SELECT COUNT(*) FROM abrigo b
      WHERE b.fk_id_localidade = l.id_localidade AND b.situacao = 'CANDIDATO') AS abrigos_candidatos,
    (SELECT COALESCE(SUM(b.capacidade_total), 0) FROM abrigo b
      WHERE b.fk_id_localidade = l.id_localidade AND b.situacao = 'ATIVO') AS capacidade_abrigos,
    (SELECT COALESCE(SUM(b.vagas_disponiveis), 0) FROM abrigo b
      WHERE b.fk_id_localidade = l.id_localidade AND b.situacao = 'ATIVO') AS vagas_abrigos,
    (SELECT COUNT(DISTINCT s.fk_id_usuario) FROM aviso_seguro s
      WHERE s.fk_id_localidade = l.id_localidade
        AND s.data_hora >= NOW() - INTERVAL 24 HOUR) AS moradores_seguros_24h
FROM localidade l
WHERE l.atendida = TRUE;

-- ---------------------------------------------------------------------
-- vw_alertas_ativos: alertas em vigor, do mais grave para o mais leve
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_alertas_ativos AS
SELECT
    al.id_alerta,
    al.tipo,
    al.nivel_severidade,
    CASE al.nivel_severidade WHEN 'CRITICO' THEN 1 WHEN 'ALTO' THEN 2
                             WHEN 'MEDIO' THEN 3 ELSE 4 END AS ordem_severidade,
    al.instrucao,
    al.data_emissao,
    TIMESTAMPDIFF(HOUR, al.data_emissao, NOW()) AS horas_ativo,
    o.id_orgao,
    o.nome AS orgao_emissor,
    GROUP_CONCAT(DISTINCT l.nome ORDER BY l.nome SEPARATOR ', ') AS cidades,
    GROUP_CONCAT(DISTINCT ar.nome ORDER BY ar.nome SEPARATOR ', ') AS areas_risco,
    COUNT(DISTINCT ar.id_area_risco) AS qtd_areas,
    COALESCE(SUM(ar.populacao_afetada), 0) AS populacao_exposta,
    (SELECT COUNT(DISTINCT s.fk_id_usuario) FROM aviso_seguro s
      WHERE s.fk_id_alerta = al.id_alerta) AS moradores_seguros
FROM alerta al
JOIN orgao_responsavel o ON o.id_orgao = al.fk_id_orgao
LEFT JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
LEFT JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
LEFT JOIN localidade l ON l.id_localidade = ar.fk_id_localidade
WHERE al.status_alerta = 'ATIVO'
GROUP BY al.id_alerta, al.tipo, al.nivel_severidade, al.instrucao, al.data_emissao, o.id_orgao, o.nome;

-- ---------------------------------------------------------------------
-- vw_fila_pedidos_ajuda: chamados SOS ainda em aberto, com prioridade
-- ---------------------------------------------------------------------
-- Prioridade: 1 = área com alerta CRÍTICO ativo, 2 = área de risco ALTO
-- ou com alerta ativo, 3 = demais. Dentro dela, o mais antigo primeiro.
CREATE OR REPLACE VIEW vw_fila_pedidos_ajuda AS
SELECT
    p.id_pedido,
    p.status,
    p.descricao,
    p.data_hora_solicitacao,
    p.data_hora_atendimento,
    TIMESTAMPDIFF(MINUTE, p.data_hora_solicitacao, NOW()) AS minutos_desde_abertura,
    u.id_usuario,
    u.nome AS morador,
    u.telefone AS telefone_morador,
    l.nome AS cidade,
    l.codigo_ibge,
    ar.id_area_risco,
    ar.nome AS area_risco,
    ar.nivel_risco,
    p.latitude,
    p.longitude,
    alerta_area.severidade_max AS alerta_ativo_na_area,
    CASE
        WHEN alerta_area.severidade_max = 'CRITICO' THEN 1
        WHEN ar.nivel_risco = 'ALTO' OR alerta_area.severidade_max IS NOT NULL THEN 2
        ELSE 3
    END AS prioridade
FROM pedido_ajuda p
JOIN usuario u ON u.id_usuario = p.fk_id_usuario
LEFT JOIN localidade l ON l.id_localidade = p.fk_id_localidade
LEFT JOIN area_risco ar ON ar.id_area_risco = p.fk_id_area_risco
LEFT JOIN (
    SELECT aar.fk_id_area_risco,
           ELT(MIN(FIELD(al.nivel_severidade, 'CRITICO', 'ALTO', 'MEDIO', 'BAIXO')),
               'CRITICO', 'ALTO', 'MEDIO', 'BAIXO') AS severidade_max
    FROM alerta al
    JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
    WHERE al.status_alerta = 'ATIVO'
    GROUP BY aar.fk_id_area_risco
) alerta_area ON alerta_area.fk_id_area_risco = p.fk_id_area_risco
WHERE p.status IN ('ABERTO', 'EM_ATENDIMENTO');

-- ---------------------------------------------------------------------
-- vw_ocupacao_abrigos: abrigos ativos, lotação e órgão gestor
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_ocupacao_abrigos AS
SELECT
    b.id_abrigo,
    b.nome AS abrigo,
    b.tipo,
    l.nome AS cidade,
    l.codigo_ibge,
    b.bairro,
    b.logradouro,
    b.telefone,
    b.capacidade_total,
    b.vagas_disponiveis,
    b.capacidade_total - b.vagas_disponiveis AS pessoas_abrigadas,
    ROUND(100 * (b.capacidade_total - b.vagas_disponiveis) / b.capacidade_total, 1) AS pct_ocupacao,
    CASE
        WHEN b.vagas_disponiveis = 0 THEN 'LOTADO'
        WHEN b.vagas_disponiveis <= b.capacidade_total * 0.1 THEN 'QUASE_LOTADO'
        ELSE 'COM_VAGAS'
    END AS faixa_ocupacao,
    CASE WHEN b.latitude IS NULL OR l.latitude IS NULL THEN NULL
         ELSE ROUND(6370986 * 2 * ASIN(LEAST(1, SQRT(
                    POWER(SIN(RADIANS(l.latitude - b.latitude) / 2), 2)
                  + COS(RADIANS(b.latitude)) * COS(RADIANS(l.latitude))
                  * POWER(SIN(RADIANS(l.longitude - b.longitude) / 2), 2)))) / 1000, 1)
    END AS km_do_centro,
    (SELECT GROUP_CONCAT(o.nome ORDER BY o.nome SEPARATOR ', ')
       FROM gestao_abrigo g JOIN orgao_responsavel o ON o.id_orgao = g.fk_id_orgao
      WHERE g.fk_id_abrigo = b.id_abrigo) AS orgaos_gestores,
    b.fonte
FROM abrigo b
LEFT JOIN localidade l ON l.id_localidade = b.fk_id_localidade
WHERE b.situacao = 'ATIVO';

-- ---------------------------------------------------------------------
-- vw_abrigos_por_cidade: ativos e candidatos por cidade e tipo de local
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_abrigos_por_cidade AS
SELECT
    l.nome AS cidade,
    l.uf,
    b.tipo,
    SUM(b.situacao = 'ATIVO') AS ativos,
    SUM(b.situacao = 'CANDIDATO') AS candidatos,
    COALESCE(SUM(CASE WHEN b.situacao = 'ATIVO' THEN b.capacidade_total END), 0) AS capacidade_ativos,
    COALESCE(SUM(CASE WHEN b.situacao = 'ATIVO' THEN b.vagas_disponiveis END), 0) AS vagas_ativos
FROM abrigo b
JOIN localidade l ON l.id_localidade = b.fk_id_localidade
GROUP BY l.nome, l.uf, b.tipo;

-- ---------------------------------------------------------------------
-- vw_historico_desastres_cidade: Atlas de Desastres consolidado por cidade
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_historico_desastres_cidade AS
SELECT
    l.id_localidade,
    l.nome AS cidade,
    l.uf,
    COUNT(d.id_desastre) AS desastres,
    COALESCE(SUM(d.mortos), 0) AS mortos,
    COALESCE(SUM(d.desabrigados), 0) AS desabrigados,
    COALESCE(SUM(d.desalojados), 0) AS desalojados,
    MIN(d.data_evento) AS primeiro_registro,
    MAX(d.data_evento) AS ultimo_registro,
    (SELECT d2.tipo FROM desastre_historico d2
      WHERE d2.fk_id_localidade = l.id_localidade
      GROUP BY d2.tipo ORDER BY COUNT(*) DESC, d2.tipo LIMIT 1) AS tipo_mais_frequente,
    (SELECT d3.data_evento FROM desastre_historico d3
      WHERE d3.fk_id_localidade = l.id_localidade
      ORDER BY d3.mortos DESC, d3.data_evento DESC LIMIT 1) AS data_evento_mais_letal
FROM localidade l
LEFT JOIN desastre_historico d ON d.fk_id_localidade = l.id_localidade
WHERE l.atendida = TRUE
GROUP BY l.id_localidade, l.nome, l.uf;

-- ---------------------------------------------------------------------
-- vw_historico_desastres_ano: série anual por cidade e tipo
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_historico_desastres_ano AS
SELECT
    l.nome AS cidade,
    l.uf,
    YEAR(d.data_evento) AS ano,
    d.tipo,
    COUNT(*) AS ocorrencias,
    SUM(d.mortos) AS mortos,
    SUM(d.desabrigados) AS desabrigados,
    SUM(d.desalojados) AS desalojados
FROM desastre_historico d
JOIN localidade l ON l.id_localidade = d.fk_id_localidade
GROUP BY l.nome, l.uf, YEAR(d.data_evento), d.tipo;

-- ---------------------------------------------------------------------
-- vw_desempenho_atendimento: tempo de resposta aos SOS por cidade
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_desempenho_atendimento AS
SELECT
    COALESCE(l.nome, '(sem cidade)') AS cidade,
    COUNT(*) AS pedidos,
    SUM(p.status = 'ABERTO') AS abertos,
    SUM(p.status = 'EM_ATENDIMENTO') AS em_atendimento,
    SUM(p.status = 'CONCLUIDO') AS concluidos,
    SUM(p.status = 'CANCELADO') AS cancelados,
    ROUND(AVG(TIMESTAMPDIFF(MINUTE, p.data_hora_solicitacao, p.data_hora_atendimento)), 1)
        AS media_min_ate_atendimento,
    ROUND(AVG(CASE WHEN p.status = 'CONCLUIDO'
                   THEN TIMESTAMPDIFF(MINUTE, p.data_hora_solicitacao, p.data_hora_encerramento) END), 1)
        AS media_min_ate_conclusao,
    ROUND(100 * SUM(p.status = 'CONCLUIDO')
              / NULLIF(SUM(p.status IN ('CONCLUIDO', 'CANCELADO')), 0), 1) AS pct_concluidos_dos_encerrados
FROM pedido_ajuda p
LEFT JOIN localidade l ON l.id_localidade = p.fk_id_localidade
GROUP BY COALESCE(l.nome, '(sem cidade)');

-- ---------------------------------------------------------------------
-- vw_areas_risco_resumo: ficha de cada área de risco
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_areas_risco_resumo AS
SELECT
    ar.id_area_risco,
    ar.nome AS area_risco,
    l.nome AS cidade,
    ar.zona,
    ar.nivel_risco,
    ar.populacao_afetada,
    (SELECT COUNT(*) FROM endereco_area_risco e
      WHERE e.fk_id_area_risco = ar.id_area_risco) AS enderecos,
    (SELECT COUNT(*) FROM evento_area_risco ear
      WHERE ear.fk_id_area_risco = ar.id_area_risco) AS ocorrencias_registradas,
    (SELECT MAX(ear.data_ocorrencia) FROM evento_area_risco ear
      WHERE ear.fk_id_area_risco = ar.id_area_risco) AS ultima_ocorrencia,
    (SELECT COUNT(*) FROM alerta al
       JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
      WHERE aar.fk_id_area_risco = ar.id_area_risco AND al.status_alerta = 'ATIVO') AS alertas_ativos,
    (SELECT COUNT(*) FROM pedido_ajuda p
      WHERE p.fk_id_area_risco = ar.id_area_risco
        AND p.status IN ('ABERTO', 'EM_ATENDIMENTO')) AS pedidos_em_aberto,
    (SELECT b.nome FROM abrigo b
      WHERE b.fk_id_localidade = ar.fk_id_localidade AND b.situacao = 'ATIVO'
        AND b.latitude IS NOT NULL AND ar.latitude IS NOT NULL
      ORDER BY 6370986 * 2 * ASIN(LEAST(1, SQRT(
                    POWER(SIN(RADIANS(ar.latitude - b.latitude) / 2), 2)
                  + COS(RADIANS(b.latitude)) * COS(RADIANS(ar.latitude))
                  * POWER(SIN(RADIANS(ar.longitude - b.longitude) / 2), 2))))
      LIMIT 1) AS abrigo_mais_proximo,
    (SELECT ROUND(MIN(6370986 * 2 * ASIN(LEAST(1, SQRT(
                    POWER(SIN(RADIANS(ar.latitude - b.latitude) / 2), 2)
                  + COS(RADIANS(b.latitude)) * COS(RADIANS(ar.latitude))
                  * POWER(SIN(RADIANS(ar.longitude - b.longitude) / 2), 2))))) / 1000, 1)
       FROM abrigo b
      WHERE b.fk_id_localidade = ar.fk_id_localidade AND b.situacao = 'ATIVO'
        AND b.latitude IS NOT NULL AND ar.latitude IS NOT NULL) AS km_abrigo_mais_proximo
FROM area_risco ar
JOIN localidade l ON l.id_localidade = ar.fk_id_localidade;

-- ---------------------------------------------------------------------
-- vw_moradores_por_cidade: cadastro de moradores (só contagens: LGPD)
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_moradores_por_cidade AS
SELECT
    l.nome AS cidade,
    l.uf,
    COUNT(e.id_endereco_usuario) AS moradores_cadastrados,
    SUM(e.cep IS NOT NULL) AS com_endereco_completo,
    SUM(e.id_endereco_usuario IS NOT NULL AND e.cep IS NULL) AS so_cidade,
    SUM(EXISTS (SELECT 1 FROM consentimento c
                 WHERE c.fk_id_usuario = e.fk_id_usuario
                   AND c.finalidade = 'ENDERECO' AND c.revogado_em IS NULL)) AS com_consentimento_vigente
FROM localidade l
LEFT JOIN endereco_usuario e ON e.fk_id_localidade = l.id_localidade
WHERE l.atendida = TRUE
GROUP BY l.nome, l.uf;

-- ---------------------------------------------------------------------
-- vw_atividade_orgaos: o que cada órgão tem e já fez
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_atividade_orgaos AS
SELECT
    o.id_orgao,
    o.nome AS orgao,
    l.nome AS cidade,
    (SELECT COUNT(*) FROM usuario u
      WHERE u.fk_id_orgao = o.id_orgao AND u.perfil = 'AGENTE') AS agentes,
    (SELECT COUNT(*) FROM alerta al WHERE al.fk_id_orgao = o.id_orgao) AS alertas_emitidos,
    (SELECT COUNT(*) FROM alerta al
      WHERE al.fk_id_orgao = o.id_orgao AND al.status_alerta = 'ATIVO') AS alertas_ativos,
    (SELECT MAX(al.data_emissao) FROM alerta al WHERE al.fk_id_orgao = o.id_orgao) AS ultimo_alerta,
    (SELECT COUNT(*) FROM gestao_abrigo g WHERE g.fk_id_orgao = o.id_orgao) AS abrigos_geridos,
    (SELECT COALESCE(SUM(b.vagas_disponiveis), 0)
       FROM gestao_abrigo g JOIN abrigo b ON b.id_abrigo = g.fk_id_abrigo
      WHERE g.fk_id_orgao = o.id_orgao AND b.situacao = 'ATIVO') AS vagas_nos_abrigos
FROM orgao_responsavel o
LEFT JOIN localidade l ON l.id_localidade = o.fk_id_localidade;

-- ---------------------------------------------------------------------
-- vw_auditoria_recente: trilha de auditoria dos últimos 30 dias
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vw_auditoria_recente AS
SELECT
    a.id_auditoria,
    a.data_hora,
    a.tabela,
    a.id_registro,
    a.operacao,
    a.resumo,
    a.id_usuario_app,
    u.nome AS usuario_app,
    u.perfil AS perfil_usuario_app,
    a.usuario_bd
FROM auditoria a
LEFT JOIN usuario u ON u.id_usuario = a.id_usuario_app
WHERE a.data_hora >= NOW() - INTERVAL 30 DAY;
