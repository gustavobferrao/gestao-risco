-- =====================================================================
-- 16 - CONFIRMAÇÃO DE CHEGADA AO ABRIGO
-- ---------------------------------------------------------------------
-- Quando o agente conclui um pedido de ajuda, o app pergunta ao morador
-- onde ele está. A resposta fica no próprio pedido (uma só por pedido):
--   - situacao_chegada: ABRIGO (chegou a um abrigo, que perde uma vaga),
--     LOCAL_SEGURO (casa, parentes...) ou PRECISA_AJUDA (abre um novo
--     pedido); NULL = ainda não respondeu (o agente acompanha esses);
--   - fk_id_abrigo_chegada: o abrigo escolhido (só com ABRIGO);
--   - data_hora_chegada: quando respondeu;
--   - data_hora_saida_abrigo: quando saiu do abrigo e a vaga voltou;
--   - fk_id_pedido_origem: no pedido novo do "ainda preciso de ajuda",
--     o pedido concluído que ele continua.
-- Na simulação as vagas reais não mudam: a API desconta das vagas do
-- abrigo só quem confirmou pela simulação e ainda não saiu.
--
-- Roda igual no MySQL (local) e no TiDB Cloud (produção). Rode uma vez só,
-- e no TiDB ANTES do deploy da API (a produção usa JPA_DDL_AUTO=none).
--   MySQL: mysql -u <usuario> -p gestao_riscos < 16_confirmacao_chegada.sql
--   TiDB:  mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY \
--                --ssl-ca=<CA> gestao_riscos < 16_confirmacao_chegada.sql
-- Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_16.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE pedido_ajuda
    ADD COLUMN situacao_chegada VARCHAR(15) NULL
        COMMENT 'Resposta do morador após a conclusão: ABRIGO, LOCAL_SEGURO ou PRECISA_AJUDA (NULL = sem resposta)';

ALTER TABLE pedido_ajuda
    ADD COLUMN fk_id_abrigo_chegada INT NULL
        COMMENT 'Abrigo onde o morador confirmou que chegou';

ALTER TABLE pedido_ajuda
    ADD COLUMN data_hora_chegada DATETIME NULL
        COMMENT 'Quando o morador respondeu onde está';

ALTER TABLE pedido_ajuda
    ADD COLUMN data_hora_saida_abrigo DATETIME NULL
        COMMENT 'Quando o morador saiu do abrigo (a vaga voltou)';

ALTER TABLE pedido_ajuda
    ADD COLUMN fk_id_pedido_origem INT NULL
        COMMENT 'Pedido concluído que este continua (ainda preciso de ajuda)';

ALTER TABLE pedido_ajuda
    ADD CONSTRAINT fk_pedido_abrigo_chegada FOREIGN KEY (fk_id_abrigo_chegada)
        REFERENCES abrigo (id_abrigo) ON UPDATE CASCADE ON DELETE SET NULL;

ALTER TABLE pedido_ajuda
    ADD CONSTRAINT fk_pedido_origem FOREIGN KEY (fk_id_pedido_origem)
        REFERENCES pedido_ajuda (id_pedido) ON UPDATE CASCADE ON DELETE SET NULL;

ALTER TABLE pedido_ajuda
    ADD CONSTRAINT ck_pedido_situacao_chegada
        CHECK (situacao_chegada IS NULL OR situacao_chegada IN ('ABRIGO', 'LOCAL_SEGURO', 'PRECISA_AJUDA'));

-- conferência
SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'gestao_riscos' AND TABLE_NAME = 'pedido_ajuda'
   AND COLUMN_NAME IN ('situacao_chegada', 'fk_id_abrigo_chegada', 'data_hora_chegada',
                       'data_hora_saida_abrigo', 'fk_id_pedido_origem');
