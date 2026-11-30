-- =====================================================================
-- 10 - AVISO DE "ESTOU SEGURO"
-- ---------------------------------------------------------------------
-- O morador avisa que está seguro (no botão SOS, no cartão do alerta ou
-- na tela cheia do alerta crítico). O aviso fica gravado para o agente
-- saber quem já está a salvo na cidade dele.
--   - a cidade vem da área de risco escolhida ou da cidade do morador;
--   - o alerta é opcional (quando o aviso responde a um alerta);
--   - o morador pode desfazer o aviso (ele é apagado).
--
-- Rode depois do 09, uma vez só. Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_10.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

CREATE TABLE aviso_seguro (
    id_aviso INT NOT NULL AUTO_INCREMENT COMMENT 'Identificador do aviso',
    fk_id_usuario INT NOT NULL COMMENT 'Morador que avisou',
    fk_id_localidade INT NULL COMMENT 'Cidade do aviso',
    fk_id_area_risco INT NULL COMMENT 'Área de risco de onde o morador avisou (opcional)',
    fk_id_alerta INT NULL COMMENT 'Alerta a que o aviso responde (opcional)',
    mensagem VARCHAR(500) NULL COMMENT 'Texto livre do morador',
    data_hora DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Quando avisou',
    CONSTRAINT pk_aviso_seguro PRIMARY KEY (id_aviso),
    CONSTRAINT fk_aviso_usuario FOREIGN KEY (fk_id_usuario)
        REFERENCES usuario (id_usuario) ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_aviso_localidade FOREIGN KEY (fk_id_localidade)
        REFERENCES localidade (id_localidade) ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_aviso_area_risco FOREIGN KEY (fk_id_area_risco)
        REFERENCES area_risco (id_area_risco) ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_aviso_alerta FOREIGN KEY (fk_id_alerta)
        REFERENCES alerta (id_alerta) ON UPDATE CASCADE ON DELETE SET NULL,
    INDEX ix_aviso_localidade_data (fk_id_localidade, data_hora),
    INDEX ix_aviso_usuario_data (fk_id_usuario, data_hora)
) ENGINE = InnoDB COMMENT = 'Avisos de "estou seguro" dos moradores';

-- conferência
SHOW CREATE TABLE aviso_seguro;
