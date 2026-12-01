-- =====================================================================
-- 11 - INSTRUÇÃO DO ALERTA
-- ---------------------------------------------------------------------
-- O agente passa a emitir e encerrar alertas pelo app, gravando na API.
-- A instrução que ele escreve para os moradores ("Deixe a área e siga
-- para o abrigo...") passa a ser guardada no alerta. Alertas sem
-- instrução continuam mostrando a frase padrão da severidade.
--
-- Rode depois do 10, uma vez só. Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_11.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE alerta
    ADD COLUMN instrucao VARCHAR(500) NULL COMMENT 'Instrução do agente para os moradores' AFTER nivel_severidade;

-- conferência
SELECT id_alerta, tipo, nivel_severidade, status_alerta, instrucao FROM alerta ORDER BY id_alerta DESC LIMIT 10;
