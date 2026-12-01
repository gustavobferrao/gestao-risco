-- =====================================================================
-- 12 - VIEWS DE RELATÓRIO, TRIGGERS E STORED PROCEDURES
-- ---------------------------------------------------------------------
-- 1. AUDITORIA: tabela que guarda quem mudou o quê (antes/depois em JSON).
-- 2. VIEWS para relatórios (painel por cidade, alertas, fila de SOS,
--    abrigos, histórico de desastres, auditoria...).
-- 3. TRIGGERS de regra de negócio (BEFORE) e de auditoria (AFTER).
-- 4. STORED PROCEDURES para as operações do agente e do morador.
--
-- As regras dos triggers repetem as da API (PedidoAjudaService,
-- AlertaService, AbrigoService). Assim o banco continua coerente mesmo
-- quando alguém altera os dados direto no SQL.
--
-- Quem fez a mudança: os triggers gravam a variável de sessão
-- @id_usuario_app (id do usuário do SafeZone) e o usuário do banco.
-- As procedures preenchem @id_usuario_app sozinhas; numa alteração manual
-- faça antes:  SET @id_usuario_app = <id do usuário>;
--
-- Rode depois do 11. Pode rodar de novo: views, triggers e procedures
-- são recriados e a tabela de auditoria não é apagada.
--
-- O mysql client precisa entender DELIMITER (mysql CLI, MySQL Workbench
-- ou DBeaver em modo script). Exemplo:
--   mysql -u <usuario> -p --default-character-set=utf8mb4 gestao_riscos < 12_views_triggers_procedures.sql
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
         ELSE ROUND(ST_Distance_Sphere(POINT(b.longitude, b.latitude),
                                       POINT(l.longitude, l.latitude)) / 1000, 1)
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
      ORDER BY ST_Distance_Sphere(POINT(b.longitude, b.latitude), POINT(ar.longitude, ar.latitude))
      LIMIT 1) AS abrigo_mais_proximo,
    (SELECT ROUND(MIN(ST_Distance_Sphere(POINT(b.longitude, b.latitude),
                                          POINT(ar.longitude, ar.latitude))) / 1000, 1)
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


-- =====================================================================
-- 3. TRIGGERS
-- =====================================================================
-- BEFORE = regra de negócio (barra com SIGNAL ou completa o registro).
-- AFTER  = auditoria (grava na tabela auditoria).
-- Obs.: ações em cascata de chave estrangeira não disparam trigger no MySQL.

DROP TRIGGER IF EXISTS trg_pedido_ajuda_bi;
DROP TRIGGER IF EXISTS trg_pedido_ajuda_bu;
DROP TRIGGER IF EXISTS trg_pedido_ajuda_ai_auditoria;
DROP TRIGGER IF EXISTS trg_pedido_ajuda_au_auditoria;
DROP TRIGGER IF EXISTS trg_alerta_bu;
DROP TRIGGER IF EXISTS trg_alerta_ai_auditoria;
DROP TRIGGER IF EXISTS trg_alerta_au_auditoria;
DROP TRIGGER IF EXISTS trg_alerta_area_risco_bi;
DROP TRIGGER IF EXISTS trg_abrigo_bu;
DROP TRIGGER IF EXISTS trg_abrigo_au_auditoria;
DROP TRIGGER IF EXISTS trg_usuario_bi;
DROP TRIGGER IF EXISTS trg_usuario_bu;
DROP TRIGGER IF EXISTS trg_usuario_au_auditoria;
DROP TRIGGER IF EXISTS trg_usuario_ad_auditoria;
DROP TRIGGER IF EXISTS trg_endereco_usuario_bi;
DROP TRIGGER IF EXISTS trg_endereco_usuario_bu;
DROP TRIGGER IF EXISTS trg_consentimento_bu;
DROP TRIGGER IF EXISTS trg_consentimento_ai_auditoria;
DROP TRIGGER IF EXISTS trg_consentimento_au_auditoria;
DROP TRIGGER IF EXISTS trg_aviso_seguro_bi;
DROP TRIGGER IF EXISTS trg_aviso_seguro_ai_auditoria;
DROP TRIGGER IF EXISTS trg_aviso_seguro_ad_auditoria;

DELIMITER $$

-- ---------------------------------------------------------------------
-- PEDIDO_AJUDA (chamado SOS)
-- ---------------------------------------------------------------------
-- Regra: todo pedido nasce ABERTO, sem horários de atendimento, e a
-- cidade vem da área de risco quando não foi informada. Cidade não
-- atendida pelo SafeZone é recusada.
CREATE TRIGGER trg_pedido_ajuda_bi
BEFORE INSERT ON pedido_ajuda
FOR EACH ROW
BEGIN
    IF NEW.status <> 'ABERTO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Todo pedido de ajuda nasce com status ABERTO.';
    END IF;

    SET NEW.data_hora_atendimento = NULL,
        NEW.data_hora_encerramento = NULL;

    IF NEW.fk_id_localidade IS NULL AND NEW.fk_id_area_risco IS NOT NULL THEN
        SET NEW.fk_id_localidade = (SELECT a.fk_id_localidade FROM area_risco a
                                     WHERE a.id_area_risco = NEW.fk_id_area_risco);
    END IF;

    IF NEW.fk_id_localidade IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM localidade l WHERE l.id_localidade = NEW.fk_id_localidade AND l.atendida = TRUE) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A cidade do pedido não é atendida pelo SafeZone.';
    END IF;
END$$

-- Regra: o status só anda para a frente, como na API:
--   ABERTO -> EM_ATENDIMENTO ou CANCELADO
--   EM_ATENDIMENTO -> CONCLUIDO ou CANCELADO
--   CONCLUIDO e CANCELADO são finais.
-- Os horários de atendimento/encerramento são preenchidos se faltarem.
CREATE TRIGGER trg_pedido_ajuda_bu
BEFORE UPDATE ON pedido_ajuda
FOR EACH ROW
BEGIN
    DECLARE v_msg VARCHAR(255);

    IF NEW.fk_id_usuario <> OLD.fk_id_usuario THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O solicitante de um pedido de ajuda não pode ser trocado.';
    END IF;

    IF NEW.status <> OLD.status THEN
        IF NOT ((OLD.status = 'ABERTO' AND NEW.status IN ('EM_ATENDIMENTO', 'CANCELADO'))
             OR (OLD.status = 'EM_ATENDIMENTO' AND NEW.status IN ('CONCLUIDO', 'CANCELADO'))) THEN
            SET v_msg = CONCAT('Transição inválida do pedido: ', OLD.status, ' -> ', NEW.status, '.');
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_msg;
        END IF;

        IF NEW.status = 'EM_ATENDIMENTO' AND NEW.data_hora_atendimento IS NULL THEN
            SET NEW.data_hora_atendimento = NOW();
        END IF;
        IF NEW.status IN ('CONCLUIDO', 'CANCELADO') AND NEW.data_hora_encerramento IS NULL THEN
            SET NEW.data_hora_encerramento = NOW();
        END IF;
    END IF;

    IF NOT (NEW.fk_id_area_risco <=> OLD.fk_id_area_risco) AND NEW.fk_id_area_risco IS NOT NULL THEN
        SET NEW.fk_id_localidade = (SELECT a.fk_id_localidade FROM area_risco a
                                     WHERE a.id_area_risco = NEW.fk_id_area_risco);
    END IF;
END$$

CREATE TRIGGER trg_pedido_ajuda_ai_auditoria
AFTER INSERT ON pedido_ajuda
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('pedido_ajuda', NEW.id_pedido, 'INSERT', 'Pedido de ajuda aberto', NULL,
            JSON_OBJECT('fk_id_usuario', NEW.fk_id_usuario, 'fk_id_area_risco', NEW.fk_id_area_risco,
                        'fk_id_localidade', NEW.fk_id_localidade, 'status', NEW.status,
                        'data_hora_solicitacao', NEW.data_hora_solicitacao),
            COALESCE(@id_usuario_app, NEW.fk_id_usuario), USER());
END$$

CREATE TRIGGER trg_pedido_ajuda_au_auditoria
AFTER UPDATE ON pedido_ajuda
FOR EACH ROW
BEGIN
    IF NOT (NEW.status <=> OLD.status)
       OR NOT (NEW.fk_id_area_risco <=> OLD.fk_id_area_risco)
       OR NOT (NEW.fk_id_localidade <=> OLD.fk_id_localidade)
       OR NOT (NEW.descricao <=> OLD.descricao) THEN
        INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
        VALUES ('pedido_ajuda', NEW.id_pedido, 'UPDATE',
                IF(NEW.status <> OLD.status, CONCAT('status ', OLD.status, ' -> ', NEW.status), 'Pedido alterado'),
                JSON_OBJECT('status', OLD.status, 'fk_id_area_risco', OLD.fk_id_area_risco,
                            'fk_id_localidade', OLD.fk_id_localidade, 'descricao', OLD.descricao,
                            'data_hora_atendimento', OLD.data_hora_atendimento,
                            'data_hora_encerramento', OLD.data_hora_encerramento),
                JSON_OBJECT('status', NEW.status, 'fk_id_area_risco', NEW.fk_id_area_risco,
                            'fk_id_localidade', NEW.fk_id_localidade, 'descricao', NEW.descricao,
                            'data_hora_atendimento', NEW.data_hora_atendimento,
                            'data_hora_encerramento', NEW.data_hora_encerramento),
                @id_usuario_app, USER());
    END IF;
END$$

-- ---------------------------------------------------------------------
-- ALERTA
-- ---------------------------------------------------------------------
-- Regra: só alerta ATIVO muda de status, e só para ENCERRADO ou
-- CANCELADO (não volta a ATIVO). O órgão emissor não muda.
CREATE TRIGGER trg_alerta_bu
BEFORE UPDATE ON alerta
FOR EACH ROW
BEGIN
    IF NEW.status_alerta <> OLD.status_alerta THEN
        IF OLD.status_alerta <> 'ATIVO' THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Só é possível alterar o status de alertas ATIVOS.';
        END IF;
        IF NEW.status_alerta NOT IN ('ENCERRADO', 'CANCELADO') THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Novo status do alerta deve ser ENCERRADO ou CANCELADO.';
        END IF;
    END IF;

    IF NEW.fk_id_orgao <> OLD.fk_id_orgao THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O órgão emissor de um alerta não pode ser trocado.';
    END IF;
END$$

CREATE TRIGGER trg_alerta_ai_auditoria
AFTER INSERT ON alerta
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('alerta', NEW.id_alerta, 'INSERT',
            CONCAT('Alerta emitido: ', NEW.tipo, ' (', NEW.nivel_severidade, ')'), NULL,
            JSON_OBJECT('fk_id_orgao', NEW.fk_id_orgao, 'tipo', NEW.tipo,
                        'nivel_severidade', NEW.nivel_severidade, 'instrucao', NEW.instrucao,
                        'status_alerta', NEW.status_alerta, 'data_emissao', NEW.data_emissao),
            @id_usuario_app, USER());
END$$

CREATE TRIGGER trg_alerta_au_auditoria
AFTER UPDATE ON alerta
FOR EACH ROW
BEGIN
    IF NOT (NEW.status_alerta <=> OLD.status_alerta)
       OR NOT (NEW.nivel_severidade <=> OLD.nivel_severidade)
       OR NOT (NEW.tipo <=> OLD.tipo)
       OR NOT (NEW.instrucao <=> OLD.instrucao) THEN
        INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
        VALUES ('alerta', NEW.id_alerta, 'UPDATE',
                IF(NEW.status_alerta <> OLD.status_alerta,
                   CONCAT('status ', OLD.status_alerta, ' -> ', NEW.status_alerta), 'Alerta alterado'),
                JSON_OBJECT('tipo', OLD.tipo, 'nivel_severidade', OLD.nivel_severidade,
                            'instrucao', OLD.instrucao, 'status_alerta', OLD.status_alerta),
                JSON_OBJECT('tipo', NEW.tipo, 'nivel_severidade', NEW.nivel_severidade,
                            'instrucao', NEW.instrucao, 'status_alerta', NEW.status_alerta),
                @id_usuario_app, USER());
    END IF;
END$$

-- Regra: área só entra em alerta que ainda está ATIVO.
CREATE TRIGGER trg_alerta_area_risco_bi
BEFORE INSERT ON alerta_area_risco
FOR EACH ROW
BEGIN
    IF NOT EXISTS (SELECT 1 FROM alerta al
                    WHERE al.id_alerta = NEW.fk_id_alerta AND al.status_alerta = 'ATIVO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Só é possível incluir áreas em um alerta ATIVO.';
    END IF;
END$$

-- ---------------------------------------------------------------------
-- ABRIGO
-- ---------------------------------------------------------------------
-- Regras: abrigo ATIVO não volta a CANDIDATO; um candidato só vira ATIVO
-- se for de cidade atendida; vagas nunca passam da capacidade.
CREATE TRIGGER trg_abrigo_bu
BEFORE UPDATE ON abrigo
FOR EACH ROW
BEGIN
    IF OLD.situacao = 'ATIVO' AND NEW.situacao = 'CANDIDATO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Um abrigo ATIVO não pode voltar a CANDIDATO.';
    END IF;

    IF OLD.situacao = 'CANDIDATO' AND NEW.situacao = 'ATIVO' AND NOT EXISTS (
        SELECT 1 FROM localidade l WHERE l.id_localidade = NEW.fk_id_localidade AND l.atendida = TRUE) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Este abrigo não fica em uma cidade atendida pelo SafeZone.';
    END IF;

    IF NEW.vagas_disponiveis IS NOT NULL AND NEW.capacidade_total IS NOT NULL
       AND NEW.vagas_disponiveis > NEW.capacidade_total THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'As vagas não podem ser maiores que a capacidade.';
    END IF;

    IF NEW.vagas_disponiveis < 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'As vagas disponíveis não podem ficar negativas.';
    END IF;
END$$

-- Auditoria só do que importa na operação: situação, capacidade e vagas.
CREATE TRIGGER trg_abrigo_au_auditoria
AFTER UPDATE ON abrigo
FOR EACH ROW
BEGIN
    IF NOT (NEW.situacao <=> OLD.situacao)
       OR NOT (NEW.capacidade_total <=> OLD.capacidade_total)
       OR NOT (NEW.vagas_disponiveis <=> OLD.vagas_disponiveis) THEN
        INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
        VALUES ('abrigo', NEW.id_abrigo, 'UPDATE',
                CASE
                    WHEN NEW.situacao <> OLD.situacao THEN CONCAT('situação ', OLD.situacao, ' -> ', NEW.situacao)
                    ELSE CONCAT('vagas ', COALESCE(OLD.vagas_disponiveis, '-'), ' -> ', COALESCE(NEW.vagas_disponiveis, '-'))
                END,
                JSON_OBJECT('situacao', OLD.situacao, 'capacidade_total', OLD.capacidade_total,
                            'vagas_disponiveis', OLD.vagas_disponiveis),
                JSON_OBJECT('situacao', NEW.situacao, 'capacidade_total', NEW.capacidade_total,
                            'vagas_disponiveis', NEW.vagas_disponiveis),
                @id_usuario_app, USER());
    END IF;
END$$

-- ---------------------------------------------------------------------
-- USUARIO
-- ---------------------------------------------------------------------
-- Regra que o 03 deixou para o service (o MySQL não aceita CHECK em
-- coluna de FK com ação referencial): AGENTE precisa de órgão e
-- CIDADAO não tem órgão.
CREATE TRIGGER trg_usuario_bi
BEFORE INSERT ON usuario
FOR EACH ROW
BEGIN
    IF NEW.perfil = 'AGENTE' AND NEW.fk_id_orgao IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário AGENTE precisa estar vinculado a um órgão.';
    END IF;
    IF NEW.perfil = 'CIDADAO' AND NEW.fk_id_orgao IS NOT NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário CIDADAO não pode estar vinculado a um órgão.';
    END IF;
    SET NEW.email = LOWER(TRIM(NEW.email));
END$$

CREATE TRIGGER trg_usuario_bu
BEFORE UPDATE ON usuario
FOR EACH ROW
BEGIN
    IF NEW.perfil = 'AGENTE' AND NEW.fk_id_orgao IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário AGENTE precisa estar vinculado a um órgão.';
    END IF;
    IF NEW.perfil = 'CIDADAO' AND NEW.fk_id_orgao IS NOT NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário CIDADAO não pode estar vinculado a um órgão.';
    END IF;
    IF NOT (NEW.cpf <=> OLD.cpf) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O CPF do usuário não pode ser alterado.';
    END IF;
    SET NEW.email = LOWER(TRIM(NEW.email));
END$$

-- A senha nunca vai para a auditoria: só a marca de que foi trocada.
CREATE TRIGGER trg_usuario_au_auditoria
AFTER UPDATE ON usuario
FOR EACH ROW
BEGIN
    IF NOT (NEW.perfil <=> OLD.perfil)
       OR NOT (NEW.fk_id_orgao <=> OLD.fk_id_orgao)
       OR NOT (NEW.email <=> OLD.email)
       OR NOT (NEW.telefone <=> OLD.telefone)
       OR NOT (NEW.senha_hash <=> OLD.senha_hash) THEN
        INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
        VALUES ('usuario', NEW.id_usuario, 'UPDATE',
                CASE
                    WHEN NEW.perfil <> OLD.perfil THEN CONCAT('perfil ', OLD.perfil, ' -> ', NEW.perfil)
                    WHEN NOT (NEW.fk_id_orgao <=> OLD.fk_id_orgao) THEN 'órgão do usuário alterado'
                    WHEN NEW.senha_hash <> OLD.senha_hash THEN 'senha alterada'
                    ELSE 'dados de contato alterados'
                END,
                JSON_OBJECT('perfil', OLD.perfil, 'fk_id_orgao', OLD.fk_id_orgao,
                            'email', OLD.email, 'telefone', OLD.telefone),
                JSON_OBJECT('perfil', NEW.perfil, 'fk_id_orgao', NEW.fk_id_orgao,
                            'email', NEW.email, 'telefone', NEW.telefone,
                            'senha_alterada', NEW.senha_hash <> OLD.senha_hash),
                @id_usuario_app, USER());
    END IF;
END$$

CREATE TRIGGER trg_usuario_ad_auditoria
AFTER DELETE ON usuario
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('usuario', OLD.id_usuario, 'DELETE', 'Usuário excluído',
            JSON_OBJECT('nome', OLD.nome, 'email', OLD.email, 'perfil', OLD.perfil,
                        'fk_id_orgao', OLD.fk_id_orgao),
            NULL, @id_usuario_app, USER());
END$$

-- ---------------------------------------------------------------------
-- ENDERECO_USUARIO
-- ---------------------------------------------------------------------
-- Regra (comentário do 05): o endereço é sempre de uma cidade atendida.
CREATE TRIGGER trg_endereco_usuario_bi
BEFORE INSERT ON endereco_usuario
FOR EACH ROW
BEGIN
    IF NOT EXISTS (SELECT 1 FROM localidade l
                    WHERE l.id_localidade = NEW.fk_id_localidade AND l.atendida = TRUE) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O endereço precisa ser de uma cidade atendida pelo SafeZone.';
    END IF;
END$$

CREATE TRIGGER trg_endereco_usuario_bu
BEFORE UPDATE ON endereco_usuario
FOR EACH ROW
BEGIN
    IF NEW.fk_id_localidade <> OLD.fk_id_localidade AND NOT EXISTS (
        SELECT 1 FROM localidade l WHERE l.id_localidade = NEW.fk_id_localidade AND l.atendida = TRUE) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O endereço precisa ser de uma cidade atendida pelo SafeZone.';
    END IF;
END$$

-- ---------------------------------------------------------------------
-- CONSENTIMENTO (LGPD)
-- ---------------------------------------------------------------------
-- Regra: o aceite é prova; não se altera titular, finalidade, versão nem
-- data do aceite, e uma revogação não pode ser desfeita (aceita-se de novo
-- com um registro novo).
CREATE TRIGGER trg_consentimento_bu
BEFORE UPDATE ON consentimento
FOR EACH ROW
BEGIN
    IF NEW.fk_id_usuario <> OLD.fk_id_usuario OR NEW.finalidade <> OLD.finalidade
       OR NEW.versao_termo <> OLD.versao_termo OR NEW.aceito_em <> OLD.aceito_em THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O registro de aceite do consentimento não pode ser alterado.';
    END IF;
    IF OLD.revogado_em IS NOT NULL AND NOT (NEW.revogado_em <=> OLD.revogado_em) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Consentimento revogado não pode ser reativado: registre um novo aceite.';
    END IF;
END$$

CREATE TRIGGER trg_consentimento_ai_auditoria
AFTER INSERT ON consentimento
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('consentimento', NEW.id_consentimento, 'INSERT',
            CONCAT('Consentimento ', NEW.finalidade, ' aceito (termo ', NEW.versao_termo, ')'), NULL,
            JSON_OBJECT('fk_id_usuario', NEW.fk_id_usuario, 'finalidade', NEW.finalidade,
                        'versao_termo', NEW.versao_termo, 'aceito_em', NEW.aceito_em),
            COALESCE(@id_usuario_app, NEW.fk_id_usuario), USER());
END$$

CREATE TRIGGER trg_consentimento_au_auditoria
AFTER UPDATE ON consentimento
FOR EACH ROW
BEGIN
    IF NOT (NEW.revogado_em <=> OLD.revogado_em) THEN
        INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
        VALUES ('consentimento', NEW.id_consentimento, 'UPDATE',
                CONCAT('Consentimento ', NEW.finalidade, ' revogado'),
                JSON_OBJECT('revogado_em', OLD.revogado_em),
                JSON_OBJECT('revogado_em', NEW.revogado_em),
                COALESCE(@id_usuario_app, NEW.fk_id_usuario), USER());
    END IF;
END$$

-- ---------------------------------------------------------------------
-- AVISO_SEGURO ("Estou seguro")
-- ---------------------------------------------------------------------
-- Regra: sem cidade informada, ela vem da área de risco, depois da área
-- do alerta e, por último, do endereço do morador.
CREATE TRIGGER trg_aviso_seguro_bi
BEFORE INSERT ON aviso_seguro
FOR EACH ROW
BEGIN
    IF NEW.fk_id_localidade IS NULL AND NEW.fk_id_area_risco IS NOT NULL THEN
        SET NEW.fk_id_localidade = (SELECT a.fk_id_localidade FROM area_risco a
                                     WHERE a.id_area_risco = NEW.fk_id_area_risco);
    END IF;
    IF NEW.fk_id_localidade IS NULL AND NEW.fk_id_alerta IS NOT NULL THEN
        SET NEW.fk_id_localidade = (SELECT MIN(a.fk_id_localidade)
                                      FROM alerta_area_risco aar
                                      JOIN area_risco a ON a.id_area_risco = aar.fk_id_area_risco
                                     WHERE aar.fk_id_alerta = NEW.fk_id_alerta);
    END IF;
    IF NEW.fk_id_localidade IS NULL THEN
        SET NEW.fk_id_localidade = (SELECT e.fk_id_localidade FROM endereco_usuario e
                                     WHERE e.fk_id_usuario = NEW.fk_id_usuario);
    END IF;
END$$

CREATE TRIGGER trg_aviso_seguro_ai_auditoria
AFTER INSERT ON aviso_seguro
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('aviso_seguro', NEW.id_aviso, 'INSERT', 'Morador avisou que está seguro', NULL,
            JSON_OBJECT('fk_id_usuario', NEW.fk_id_usuario, 'fk_id_localidade', NEW.fk_id_localidade,
                        'fk_id_area_risco', NEW.fk_id_area_risco, 'fk_id_alerta', NEW.fk_id_alerta,
                        'data_hora', NEW.data_hora),
            COALESCE(@id_usuario_app, NEW.fk_id_usuario), USER());
END$$

-- O morador pode desfazer o aviso (o registro é apagado): a auditoria
-- guarda que ele existiu.
CREATE TRIGGER trg_aviso_seguro_ad_auditoria
AFTER DELETE ON aviso_seguro
FOR EACH ROW
BEGIN
    INSERT INTO auditoria (tabela, id_registro, operacao, resumo, dados_antes, dados_depois, id_usuario_app, usuario_bd)
    VALUES ('aviso_seguro', OLD.id_aviso, 'DELETE', 'Morador desfez o aviso de seguro',
            JSON_OBJECT('fk_id_usuario', OLD.fk_id_usuario, 'fk_id_localidade', OLD.fk_id_localidade,
                        'fk_id_area_risco', OLD.fk_id_area_risco, 'fk_id_alerta', OLD.fk_id_alerta,
                        'data_hora', OLD.data_hora),
            NULL, COALESCE(@id_usuario_app, OLD.fk_id_usuario), USER());
END$$

DELIMITER ;


-- =====================================================================
-- 4. STORED PROCEDURES
-- =====================================================================
-- Erros de regra saem com SQLSTATE 45000 e uma mensagem em português.
-- As procedures que gravam abrem a própria transação: se algo falhar,
-- desfazem tudo e repassam o erro (RESIGNAL).

DROP PROCEDURE IF EXISTS sp_validar_agente;
DROP PROCEDURE IF EXISTS sp_abrir_pedido_ajuda;
DROP PROCEDURE IF EXISTS sp_atender_pedido_ajuda;
DROP PROCEDURE IF EXISTS sp_encerrar_pedido_ajuda;
DROP PROCEDURE IF EXISTS sp_emitir_alerta;
DROP PROCEDURE IF EXISTS sp_encerrar_alerta;
DROP PROCEDURE IF EXISTS sp_encerrar_alertas_antigos;
DROP PROCEDURE IF EXISTS sp_confirmar_abrigo;
DROP PROCEDURE IF EXISTS sp_movimentar_abrigo;
DROP PROCEDURE IF EXISTS sp_abrigos_proximos;
DROP PROCEDURE IF EXISTS sp_registrar_aviso_seguro;
DROP PROCEDURE IF EXISTS sp_revogar_consentimento;
DROP PROCEDURE IF EXISTS sp_relatorio_cidade;

DELIMITER $$

-- ---------------------------------------------------------------------
-- sp_validar_agente: confere se o usuário é AGENTE e devolve o órgão.
-- Usada pelas outras procedures.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_validar_agente(IN p_id_usuario INT, OUT p_id_orgao INT)
BEGIN
    DECLARE v_perfil VARCHAR(10) DEFAULT NULL;
    DECLARE v_orgao INT DEFAULT NULL;

    SELECT u.perfil, u.fk_id_orgao INTO v_perfil, v_orgao
    FROM usuario u WHERE u.id_usuario = p_id_usuario;

    IF v_perfil IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário não encontrado.';
    END IF;
    IF v_perfil <> 'AGENTE' OR v_orgao IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Apenas agentes vinculados a um órgão podem fazer esta operação.';
    END IF;

    SET p_id_orgao = v_orgao;
END$$

-- ---------------------------------------------------------------------
-- sp_abrir_pedido_ajuda: morador abre um SOS.
-- Cidade: da área de risco ou, sem área, do código IBGE informado.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_abrir_pedido_ajuda(
    IN  p_id_usuario    INT,
    IN  p_id_area_risco INT,
    IN  p_codigo_ibge   CHAR(7),
    IN  p_descricao     VARCHAR(1000),
    IN  p_latitude      DECIMAL(9,6),
    IN  p_longitude     DECIMAL(9,6),
    OUT p_id_pedido     INT)
BEGIN
    DECLARE v_localidade INT DEFAULT NULL;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF NOT EXISTS (SELECT 1 FROM usuario WHERE id_usuario = p_id_usuario) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário não encontrado.';
    END IF;
    IF p_descricao IS NULL OR TRIM(p_descricao) = '' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Descreva a situação no pedido de ajuda.';
    END IF;

    IF p_id_area_risco IS NOT NULL THEN
        SELECT fk_id_localidade INTO v_localidade FROM area_risco WHERE id_area_risco = p_id_area_risco;
        IF v_localidade IS NULL THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Área de risco não encontrada.';
        END IF;
    ELSEIF p_codigo_ibge IS NOT NULL THEN
        SELECT id_localidade INTO v_localidade FROM localidade WHERE codigo_ibge = p_codigo_ibge;
        IF v_localidade IS NULL THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Cidade não encontrada.';
        END IF;
    END IF;

    SET @id_usuario_app = p_id_usuario;
    START TRANSACTION;
    INSERT INTO pedido_ajuda (fk_id_usuario, fk_id_area_risco, fk_id_localidade, descricao,
                              status, latitude, longitude)
    VALUES (p_id_usuario, p_id_area_risco, v_localidade, TRIM(p_descricao),
            'ABERTO', p_latitude, p_longitude);
    SET p_id_pedido = LAST_INSERT_ID();
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_atender_pedido_ajuda: agente assume um pedido ABERTO.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_atender_pedido_ajuda(IN p_id_pedido INT, IN p_id_agente INT)
BEGIN
    DECLARE v_orgao INT;
    DECLARE v_status VARCHAR(15) DEFAULT NULL;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    CALL sp_validar_agente(p_id_agente, v_orgao);
    SET @id_usuario_app = p_id_agente;

    START TRANSACTION;
    -- trava a linha: dois agentes não pegam o mesmo pedido
    SELECT status INTO v_status FROM pedido_ajuda WHERE id_pedido = p_id_pedido FOR UPDATE;
    IF v_status IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Pedido de ajuda não encontrado.';
    END IF;
    IF v_status <> 'ABERTO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Só pedidos ABERTOS podem entrar em atendimento.';
    END IF;

    UPDATE pedido_ajuda
       SET status = 'EM_ATENDIMENTO', data_hora_atendimento = NOW()
     WHERE id_pedido = p_id_pedido;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_encerrar_pedido_ajuda: conclui ou cancela um pedido.
-- Agente: CONCLUIDO ou CANCELADO. Morador: só CANCELADO e só o próprio
-- pedido (como no botão "Cancelar" do app).
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_encerrar_pedido_ajuda(
    IN p_id_pedido   INT,
    IN p_id_usuario  INT,
    IN p_novo_status VARCHAR(15))
BEGIN
    DECLARE v_perfil VARCHAR(10) DEFAULT NULL;
    DECLARE v_status VARCHAR(15) DEFAULT NULL;
    DECLARE v_dono INT DEFAULT NULL;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF p_novo_status NOT IN ('CONCLUIDO', 'CANCELADO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Novo status deve ser CONCLUIDO ou CANCELADO.';
    END IF;

    SELECT perfil INTO v_perfil FROM usuario WHERE id_usuario = p_id_usuario;
    IF v_perfil IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário não encontrado.';
    END IF;
    SET @id_usuario_app = p_id_usuario;

    START TRANSACTION;
    SELECT status, fk_id_usuario INTO v_status, v_dono
    FROM pedido_ajuda WHERE id_pedido = p_id_pedido FOR UPDATE;
    IF v_status IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Pedido de ajuda não encontrado.';
    END IF;

    IF v_perfil = 'CIDADAO' THEN
        IF v_dono <> p_id_usuario THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Só quem abriu o pedido pode cancelá-lo.';
        END IF;
        IF p_novo_status <> 'CANCELADO' THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O morador só pode cancelar o pedido.';
        END IF;
    END IF;

    -- a transição (ex.: ABERTO -> CONCLUIDO é inválida) é conferida no trigger
    UPDATE pedido_ajuda
       SET status = p_novo_status, data_hora_encerramento = NOW()
     WHERE id_pedido = p_id_pedido;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_emitir_alerta: agente emite um alerta para uma ou mais áreas.
-- p_areas é um array JSON com os ids das áreas, ex.: '[3, 7]'.
-- O órgão emissor é sempre o do agente.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_emitir_alerta(
    IN  p_id_agente  INT,
    IN  p_tipo       VARCHAR(60),
    IN  p_severidade VARCHAR(10),
    IN  p_instrucao  VARCHAR(500),
    IN  p_areas      JSON,
    OUT p_id_alerta  INT)
BEGIN
    DECLARE v_orgao INT;
    DECLARE v_pedidas INT;
    DECLARE v_existentes INT;
    DECLARE v_msg VARCHAR(255);

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    CALL sp_validar_agente(p_id_agente, v_orgao);

    IF p_tipo IS NULL OR TRIM(p_tipo) = '' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Informe o tipo do alerta.';
    END IF;
    IF p_severidade NOT IN ('BAIXO', 'MEDIO', 'ALTO', 'CRITICO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Severidade deve ser BAIXO, MEDIO, ALTO ou CRITICO.';
    END IF;
    IF p_areas IS NULL OR JSON_TYPE(p_areas) <> 'ARRAY' OR JSON_LENGTH(p_areas) = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Informe ao menos uma área de risco (array JSON de ids).';
    END IF;

    SELECT COUNT(DISTINCT j.id), COUNT(DISTINCT a.id_area_risco)
      INTO v_pedidas, v_existentes
      FROM JSON_TABLE(p_areas, '$[*]' COLUMNS (id INT PATH '$')) j
      LEFT JOIN area_risco a ON a.id_area_risco = j.id;
    IF v_existentes < v_pedidas THEN
        SELECT CONCAT('Áreas de risco inexistentes: ', GROUP_CONCAT(j.id ORDER BY j.id))
          INTO v_msg
          FROM JSON_TABLE(p_areas, '$[*]' COLUMNS (id INT PATH '$')) j
          LEFT JOIN area_risco a ON a.id_area_risco = j.id
         WHERE a.id_area_risco IS NULL;
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_msg;
    END IF;

    SET @id_usuario_app = p_id_agente;
    START TRANSACTION;
    INSERT INTO alerta (fk_id_orgao, tipo, nivel_severidade, instrucao, data_emissao, status_alerta)
    VALUES (v_orgao, TRIM(p_tipo), p_severidade, NULLIF(TRIM(p_instrucao), ''), NOW(), 'ATIVO');
    SET p_id_alerta = LAST_INSERT_ID();

    INSERT INTO alerta_area_risco (fk_id_alerta, fk_id_area_risco)
    SELECT DISTINCT p_id_alerta, j.id
      FROM JSON_TABLE(p_areas, '$[*]' COLUMNS (id INT PATH '$')) j;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_encerrar_alerta: agente encerra ou cancela um alerta do seu órgão.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_encerrar_alerta(
    IN p_id_alerta   INT,
    IN p_id_agente   INT,
    IN p_novo_status VARCHAR(10))
BEGIN
    DECLARE v_orgao INT;
    DECLARE v_orgao_alerta INT DEFAULT NULL;
    DECLARE v_status VARCHAR(10);

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    CALL sp_validar_agente(p_id_agente, v_orgao);
    IF p_novo_status NOT IN ('ENCERRADO', 'CANCELADO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Novo status deve ser ENCERRADO ou CANCELADO.';
    END IF;

    SET @id_usuario_app = p_id_agente;
    START TRANSACTION;
    SELECT fk_id_orgao, status_alerta INTO v_orgao_alerta, v_status
    FROM alerta WHERE id_alerta = p_id_alerta FOR UPDATE;
    IF v_orgao_alerta IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Alerta não encontrado.';
    END IF;
    IF v_orgao_alerta <> v_orgao THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Alerta pertence a outro órgão.';
    END IF;

    UPDATE alerta SET status_alerta = p_novo_status WHERE id_alerta = p_id_alerta;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_encerrar_alertas_antigos: rotina de limpeza. Encerra alertas ATIVOS
-- emitidos há mais de p_horas horas e devolve quantos foram encerrados.
-- Pode ser agendada com um EVENT (exemplo no fim do script).
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_encerrar_alertas_antigos(IN p_horas INT, OUT p_encerrados INT)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF p_horas IS NULL OR p_horas <= 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Informe um número de horas maior que zero.';
    END IF;

    SET @id_usuario_app = NULL;
    START TRANSACTION;
    UPDATE alerta
       SET status_alerta = 'ENCERRADO'
     WHERE status_alerta = 'ATIVO'
       AND data_emissao < NOW() - INTERVAL p_horas HOUR;
    SET p_encerrados = ROW_COUNT();
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_confirmar_abrigo: agente confirma um local (candidato ou já ativo),
-- informa capacidade, vagas e telefone, e o órgão dele passa a gerir o
-- abrigo. Mesmo comportamento do AbrigoService.salvarOperacao.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_confirmar_abrigo(
    IN p_id_abrigo  INT,
    IN p_id_agente  INT,
    IN p_capacidade INT,
    IN p_vagas      INT,
    IN p_telefone   VARCHAR(15))
BEGIN
    DECLARE v_orgao INT;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    CALL sp_validar_agente(p_id_agente, v_orgao);

    IF NOT EXISTS (SELECT 1 FROM abrigo WHERE id_abrigo = p_id_abrigo) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Abrigo não encontrado.';
    END IF;
    IF p_capacidade IS NULL OR p_capacidade <= 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A capacidade deve ser maior que zero.';
    END IF;
    IF p_vagas IS NULL OR p_vagas < 0 OR p_vagas > p_capacidade THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'As vagas devem ficar entre zero e a capacidade.';
    END IF;

    SET @id_usuario_app = p_id_agente;
    START TRANSACTION;
    -- cidade atendida e demais regras: trigger trg_abrigo_bu
    UPDATE abrigo
       SET capacidade_total = p_capacidade,
           vagas_disponiveis = p_vagas,
           telefone = NULLIF(TRIM(p_telefone), ''),
           situacao = 'ATIVO'
     WHERE id_abrigo = p_id_abrigo;

    INSERT IGNORE INTO gestao_abrigo (fk_id_orgao, fk_id_abrigo, data_inicio_gestao)
    VALUES (v_orgao, p_id_abrigo, CURRENT_DATE);
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_movimentar_abrigo: registra entrada e saída de pessoas num abrigo
-- ativo, atualizando as vagas. Devolve as vagas que sobraram.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_movimentar_abrigo(
    IN  p_id_abrigo INT,
    IN  p_entradas  INT,
    IN  p_saidas    INT,
    OUT p_vagas     INT)
BEGIN
    DECLARE v_situacao VARCHAR(10) DEFAULT NULL;
    DECLARE v_capacidade INT;
    DECLARE v_vagas INT;
    DECLARE v_novas INT;
    DECLARE v_msg VARCHAR(255);

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    SET p_entradas = COALESCE(p_entradas, 0), p_saidas = COALESCE(p_saidas, 0);
    IF p_entradas < 0 OR p_saidas < 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Entradas e saídas não podem ser negativas.';
    END IF;

    START TRANSACTION;
    SELECT situacao, capacidade_total, vagas_disponiveis
      INTO v_situacao, v_capacidade, v_vagas
      FROM abrigo WHERE id_abrigo = p_id_abrigo FOR UPDATE;
    IF v_situacao IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Abrigo não encontrado.';
    END IF;
    IF v_situacao <> 'ATIVO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Só abrigos ATIVOS recebem pessoas.';
    END IF;

    SET v_novas = v_vagas - p_entradas + p_saidas;
    IF v_novas < 0 THEN
        SET v_msg = CONCAT('Abrigo sem vagas suficientes: restam ', v_vagas, '.');
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_msg;
    END IF;
    IF v_novas > v_capacidade THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Saem mais pessoas do que as que estão abrigadas.';
    END IF;

    UPDATE abrigo SET vagas_disponiveis = v_novas WHERE id_abrigo = p_id_abrigo;
    SET p_vagas = v_novas;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_abrigos_proximos: abrigos ATIVOS com vaga mais perto de um ponto.
-- Sem ponto, mede do centro da cidade (como o app faz desde a fase 3).
-- Respeita o raio da cidade (São Paulo: 10 km da Sé).
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_abrigos_proximos(
    IN p_codigo_ibge CHAR(7),
    IN p_latitude    DECIMAL(9,6),
    IN p_longitude   DECIMAL(9,6),
    IN p_limite      INT)
BEGIN
    DECLARE v_localidade INT DEFAULT NULL;
    DECLARE v_lat DECIMAL(9,6);
    DECLARE v_lng DECIMAL(9,6);
    DECLARE v_lat_centro DECIMAL(9,6);
    DECLARE v_lng_centro DECIMAL(9,6);
    DECLARE v_raio_km DECIMAL(5,1);

    SELECT id_localidade, latitude, longitude, raio_abrigos_km
      INTO v_localidade, v_lat_centro, v_lng_centro, v_raio_km
      FROM localidade WHERE codigo_ibge = p_codigo_ibge AND atendida = TRUE;
    IF v_localidade IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Cidade não encontrada ou não atendida pelo SafeZone.';
    END IF;

    SET v_lat = COALESCE(p_latitude, v_lat_centro),
        v_lng = COALESCE(p_longitude, v_lng_centro),
        p_limite = COALESCE(NULLIF(p_limite, 0), 5);

    SELECT b.id_abrigo, b.nome, b.tipo, b.logradouro, b.bairro, b.telefone,
           b.capacidade_total, b.vagas_disponiveis, b.latitude, b.longitude,
           ROUND(ST_Distance_Sphere(POINT(b.longitude, b.latitude), POINT(v_lng, v_lat)) / 1000, 2) AS distancia_km
      FROM abrigo b
     WHERE b.fk_id_localidade = v_localidade
       AND b.situacao = 'ATIVO'
       AND b.vagas_disponiveis > 0
       AND b.latitude IS NOT NULL
       AND (v_raio_km IS NULL OR
            ST_Distance_Sphere(POINT(b.longitude, b.latitude), POINT(v_lng_centro, v_lat_centro)) <= v_raio_km * 1000)
     ORDER BY distancia_km
     LIMIT p_limite;
END$$

-- ---------------------------------------------------------------------
-- sp_registrar_aviso_seguro: morador avisa "Estou seguro".
-- Se ele já avisou para o mesmo alerta, não duplica: devolve o aviso
-- que já existe.
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_registrar_aviso_seguro(
    IN  p_id_usuario    INT,
    IN  p_id_area_risco INT,
    IN  p_id_alerta     INT,
    IN  p_mensagem      VARCHAR(500),
    OUT p_id_aviso      INT)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF NOT EXISTS (SELECT 1 FROM usuario WHERE id_usuario = p_id_usuario) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário não encontrado.';
    END IF;
    IF p_id_alerta IS NOT NULL AND NOT EXISTS (SELECT 1 FROM alerta WHERE id_alerta = p_id_alerta) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Alerta não encontrado.';
    END IF;
    IF p_id_area_risco IS NOT NULL AND NOT EXISTS (SELECT 1 FROM area_risco WHERE id_area_risco = p_id_area_risco) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Área de risco não encontrada.';
    END IF;

    SET p_id_aviso = NULL;
    IF p_id_alerta IS NOT NULL THEN
        SELECT MAX(id_aviso) INTO p_id_aviso FROM aviso_seguro
         WHERE fk_id_usuario = p_id_usuario AND fk_id_alerta = p_id_alerta;
    END IF;

    IF p_id_aviso IS NULL THEN
        SET @id_usuario_app = p_id_usuario;
        START TRANSACTION;
        -- a cidade é completada pelo trigger trg_aviso_seguro_bi
        INSERT INTO aviso_seguro (fk_id_usuario, fk_id_area_risco, fk_id_alerta, mensagem)
        VALUES (p_id_usuario, p_id_area_risco, p_id_alerta, NULLIF(TRIM(p_mensagem), ''));
        SET p_id_aviso = LAST_INSERT_ID();
        COMMIT;
    END IF;
END$$

-- ---------------------------------------------------------------------
-- sp_revogar_consentimento: LGPD. Revoga os consentimentos vigentes de
-- uma finalidade. Com finalidade ENDERECO, o endereço é apagado também
-- (sem consentimento, o SafeZone não pode guardá-lo).
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_revogar_consentimento(
    IN  p_id_usuario INT,
    IN  p_finalidade VARCHAR(20),
    OUT p_revogados  INT)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF NOT EXISTS (SELECT 1 FROM usuario WHERE id_usuario = p_id_usuario) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Usuário não encontrado.';
    END IF;

    SET @id_usuario_app = p_id_usuario;
    START TRANSACTION;
    UPDATE consentimento
       SET revogado_em = NOW()
     WHERE fk_id_usuario = p_id_usuario
       AND finalidade = p_finalidade
       AND revogado_em IS NULL;
    SET p_revogados = ROW_COUNT();

    IF p_finalidade = 'ENDERECO' AND p_revogados > 0 THEN
        DELETE FROM endereco_usuario WHERE fk_id_usuario = p_id_usuario;
    END IF;
    COMMIT;
END$$

-- ---------------------------------------------------------------------
-- sp_relatorio_cidade: relatório de um período para uma cidade.
-- Devolve 4 resultados:
--   1. resumo (alertas, pedidos, avisos de seguro e tempo de resposta);
--   2. alertas emitidos no período;
--   3. pedidos de ajuda por status;
--   4. desastres históricos do Atlas na mesma época do ano (meses do período).
-- ---------------------------------------------------------------------
CREATE PROCEDURE sp_relatorio_cidade(
    IN p_codigo_ibge CHAR(7),
    IN p_inicio      DATE,
    IN p_fim         DATE)
BEGIN
    DECLARE v_localidade INT DEFAULT NULL;
    DECLARE v_cidade VARCHAR(120);
    DECLARE v_de DATETIME;
    DECLARE v_ate DATETIME;

    SELECT id_localidade, nome INTO v_localidade, v_cidade
      FROM localidade WHERE codigo_ibge = p_codigo_ibge;
    IF v_localidade IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Cidade não encontrada.';
    END IF;
    IF p_inicio IS NULL OR p_fim IS NULL OR p_fim < p_inicio THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Período inválido: informe início e fim (fim >= início).';
    END IF;

    SET v_de = p_inicio, v_ate = p_fim + INTERVAL 1 DAY;

    -- 1. resumo
    SELECT v_cidade AS cidade, p_inicio AS inicio, p_fim AS fim,
        (SELECT COUNT(DISTINCT al.id_alerta)
           FROM alerta al
           JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
           JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
          WHERE ar.fk_id_localidade = v_localidade
            AND al.data_emissao >= v_de AND al.data_emissao < v_ate) AS alertas_emitidos,
        (SELECT COUNT(*) FROM pedido_ajuda p
          WHERE p.fk_id_localidade = v_localidade
            AND p.data_hora_solicitacao >= v_de AND p.data_hora_solicitacao < v_ate) AS pedidos_ajuda,
        (SELECT ROUND(AVG(TIMESTAMPDIFF(MINUTE, p.data_hora_solicitacao, p.data_hora_atendimento)), 1)
           FROM pedido_ajuda p
          WHERE p.fk_id_localidade = v_localidade
            AND p.data_hora_solicitacao >= v_de AND p.data_hora_solicitacao < v_ate) AS media_min_ate_atendimento,
        (SELECT COUNT(DISTINCT s.fk_id_usuario) FROM aviso_seguro s
          WHERE s.fk_id_localidade = v_localidade
            AND s.data_hora >= v_de AND s.data_hora < v_ate) AS moradores_que_avisaram_seguro;

    -- 2. alertas do período
    SELECT DISTINCT al.id_alerta, al.data_emissao, al.tipo, al.nivel_severidade,
           al.status_alerta, o.nome AS orgao
      FROM alerta al
      JOIN orgao_responsavel o ON o.id_orgao = al.fk_id_orgao
      JOIN alerta_area_risco aar ON aar.fk_id_alerta = al.id_alerta
      JOIN area_risco ar ON ar.id_area_risco = aar.fk_id_area_risco
     WHERE ar.fk_id_localidade = v_localidade
       AND al.data_emissao >= v_de AND al.data_emissao < v_ate
     ORDER BY al.data_emissao;

    -- 3. pedidos por status
    SELECT p.status, COUNT(*) AS pedidos
      FROM pedido_ajuda p
     WHERE p.fk_id_localidade = v_localidade
       AND p.data_hora_solicitacao >= v_de AND p.data_hora_solicitacao < v_ate
     GROUP BY p.status
     ORDER BY FIELD(p.status, 'ABERTO', 'EM_ATENDIMENTO', 'CONCLUIDO', 'CANCELADO');

    -- 4. histórico do Atlas nos mesmos meses do ano (sazonalidade)
    SELECT d.data_evento, d.tipo, d.mortos, d.desabrigados, d.desalojados
      FROM desastre_historico d
     WHERE d.fk_id_localidade = v_localidade
       AND (CASE WHEN TIMESTAMPDIFF(MONTH, p_inicio, p_fim) >= 11 THEN TRUE
                 WHEN MONTH(p_inicio) <= MONTH(p_fim)
                      THEN MONTH(d.data_evento) BETWEEN MONTH(p_inicio) AND MONTH(p_fim)
                 ELSE MONTH(d.data_evento) >= MONTH(p_inicio) OR MONTH(d.data_evento) <= MONTH(p_fim)
            END)
     ORDER BY d.mortos DESC, d.data_evento DESC
     LIMIT 20;
END$$

DELIMITER ;


-- =====================================================================
-- 5. CONFERÊNCIA
-- =====================================================================
SELECT 'VIEW' AS tipo, TABLE_NAME AS nome
  FROM information_schema.VIEWS WHERE TABLE_SCHEMA = 'gestao_riscos'
UNION ALL
SELECT 'TRIGGER', TRIGGER_NAME
  FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = 'gestao_riscos'
UNION ALL
SELECT 'PROCEDURE', ROUTINE_NAME
  FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = 'gestao_riscos' AND ROUTINE_TYPE = 'PROCEDURE'
ORDER BY tipo, nome;

-- =====================================================================
-- EXEMPLOS DE USO (não rodam: estão comentados)
-- =====================================================================
-- SELECT * FROM vw_painel_cidade;
-- SELECT * FROM vw_alertas_ativos ORDER BY ordem_severidade, data_emissao;
-- SELECT * FROM vw_fila_pedidos_ajuda WHERE codigo_ibge = '3303906' ORDER BY prioridade, data_hora_solicitacao;
-- SELECT * FROM vw_historico_desastres_cidade ORDER BY mortos DESC;
--
-- CALL sp_abrir_pedido_ajuda(3, NULL, '3303906', 'Água entrando em casa', NULL, NULL, @pedido);
-- CALL sp_atender_pedido_ajuda(@pedido, 1);
-- CALL sp_encerrar_pedido_ajuda(@pedido, 1, 'CONCLUIDO');
-- CALL sp_emitir_alerta(1, 'Chuva forte', 'ALTO', 'Evite a encosta.', '[1, 2]', @alerta);
-- CALL sp_encerrar_alerta(@alerta, 1, 'ENCERRADO');
-- CALL sp_abrigos_proximos('3303906', NULL, NULL, 3);
-- CALL sp_relatorio_cidade('3303906', '2026-01-01', '2026-12-31');
--
-- Encerrar sozinho, de hora em hora, alertas com mais de 72 h
-- (precisa de SET GLOBAL event_scheduler = ON):
-- CREATE EVENT ev_encerrar_alertas_antigos ON SCHEDULE EVERY 1 HOUR
--   DO CALL sp_encerrar_alertas_antigos(72, @encerrados);
