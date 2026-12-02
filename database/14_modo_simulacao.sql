-- =====================================================================
-- 14 - MODO SIMULAÇÃO (simpósio)
-- ---------------------------------------------------------------------
-- O visitante explora o app normalmente e, na hora da simulação, toca em
-- "Entrar na simulação": passa a "estar" na faculdade. O endereço real
-- dele não muda; a posição da simulação vem da configuração da API
-- (SIMULACAO_*), não do banco.
--   - usuario.modo_simulacao: o usuário está participando da simulação agora.
--   - area_risco.simulacao: área do exercício (a faculdade). Quem está na
--     simulação (morador ou agente) só vê essas áreas e os alertas delas;
--     quem está fora nunca as vê.
--   - pedido_ajuda.simulacao e aviso_seguro.simulacao: SOS e "estou seguro"
--     feitos durante a simulação. Só aparecem para quem está nela.
--
-- Roda igual no MySQL (local) e no TiDB Cloud (produção). Rode uma vez só,
-- e no TiDB ANTES do deploy da API (a produção usa JPA_DDL_AUTO=none).
--   mysql -u <usuario> -p gestao_riscos < 14_modo_simulacao.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE usuario
    ADD COLUMN modo_simulacao BOOLEAN NOT NULL DEFAULT FALSE
        COMMENT 'Participando da simulação do simpósio agora (posição = faculdade)';

-- ---------------------------------------------------------------------
-- Áreas da simulação: o agente em modo simulação só emite alertas para
-- elas, e só quem está na simulação vê essas áreas e esses alertas.
-- ---------------------------------------------------------------------
ALTER TABLE area_risco
    ADD COLUMN simulacao BOOLEAN NOT NULL DEFAULT FALSE
        COMMENT 'Área do exercício do simpósio (fora do app normal)';

-- A faculdade como área de risco da simulação, em São Paulo.
-- O ponto é o centro da cidade até você ter o do campus; depois atualize:
--   UPDATE area_risco SET latitude = <lat>, longitude = <lng>, nome = '<nome>'
--    WHERE simulacao = TRUE AND nome = 'Faculdade (simulação)';
INSERT INTO area_risco (fk_id_localidade, nome, populacao_afetada, descricao, zona, nivel_risco, latitude, longitude, simulacao)
SELECT l.id_localidade, 'Faculdade (simulação)', 0,
       'Área do exercício de emergência do simpósio.', 'URBANA', 'ALTO',
       -23.550651, -46.633382, TRUE
  FROM localidade l
 WHERE l.codigo_ibge = '3550308';

-- ---------------------------------------------------------------------
-- SOS e "estou seguro" do exercício: separados dos reais
-- ---------------------------------------------------------------------
ALTER TABLE pedido_ajuda
    ADD COLUMN simulacao BOOLEAN NOT NULL DEFAULT FALSE
        COMMENT 'Pedido feito durante a simulação do simpósio';

ALTER TABLE aviso_seguro
    ADD COLUMN simulacao BOOLEAN NOT NULL DEFAULT FALSE
        COMMENT 'Aviso feito durante a simulação do simpósio';

-- Conferência
SELECT id_area_risco, nome, latitude, longitude, simulacao FROM area_risco WHERE simulacao = TRUE;
SELECT COLUMN_NAME, IS_NULLABLE, COLUMN_DEFAULT
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'gestao_riscos' AND TABLE_NAME = 'usuario' AND COLUMN_NAME = 'modo_simulacao';
