-- =====================================================================
-- 09 - PEDIDOS DE AJUDA COM CIDADE E HORÁRIOS DO ATENDIMENTO
-- ---------------------------------------------------------------------
-- O SOS do app passa a gravar o pedido de verdade. Para o agente filtrar
-- os pedidos da cidade em que trabalha, e para o morador acompanhar o
-- andamento, o pedido ganha:
--   - fk_id_localidade: a cidade do pedido (vem da área de risco ou,
--     quando o morador escolhe "outro lugar", da cidade dele);
--   - data_hora_atendimento: quando um agente começou a atender;
--   - data_hora_encerramento: quando foi concluído ou cancelado.
-- Os pedidos que já existem ganham a cidade da área de risco deles.
--
-- Rode depois do 08, uma vez só. Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_09.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE pedido_ajuda
    ADD COLUMN fk_id_localidade INT NULL COMMENT 'Cidade do pedido' AFTER fk_id_area_risco,
    ADD COLUMN data_hora_atendimento DATETIME NULL COMMENT 'Início do atendimento' AFTER data_hora_solicitacao,
    ADD COLUMN data_hora_encerramento DATETIME NULL COMMENT 'Conclusão ou cancelamento' AFTER data_hora_atendimento,
    ADD CONSTRAINT fk_pedido_localidade FOREIGN KEY (fk_id_localidade)
        REFERENCES localidade (id_localidade) ON UPDATE CASCADE ON DELETE RESTRICT,
    ADD INDEX ix_pedido_localidade_status (fk_id_localidade, status, data_hora_solicitacao);

UPDATE pedido_ajuda p
JOIN area_risco a ON a.id_area_risco = p.fk_id_area_risco
SET p.fk_id_localidade = a.fk_id_localidade
WHERE p.fk_id_localidade IS NULL;

-- conferência: pedidos por cidade e status
SELECT COALESCE(l.nome, '(sem cidade)') AS cidade, p.status, COUNT(*) AS pedidos
FROM pedido_ajuda p
LEFT JOIN localidade l ON l.id_localidade = p.fk_id_localidade
GROUP BY cidade, p.status
ORDER BY cidade, p.status;
