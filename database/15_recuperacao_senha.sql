-- =====================================================================
-- 15 - RECUPERAÇÃO DE SENHA POR PERGUNTAS DE SEGURANÇA
-- ---------------------------------------------------------------------
-- Quem tem senha (não só Google) escreve 3 perguntas e respostas no
-- cadastro (ou depois, em Preferências). Para trocar a senha esquecida,
-- responde as 3; se estiverem certas, define uma senha nova.
--   - pergunta_seguranca: a pergunta fica em texto (o usuário precisa vê-la);
--     a resposta fica só em hash BCrypt, já normalizada (minúsculas, sem
--     acentos e sem espaços extras);
--   - usuario.senha_alterada_em: quando a senha foi trocada pela última vez.
--     Tokens emitidos antes disso deixam de valer (derruba sessões antigas).
--
-- Roda igual no MySQL (local) e no TiDB Cloud (produção). Rode uma vez só,
-- e no TiDB ANTES do deploy da API (a produção usa JPA_DDL_AUTO=none).
--   MySQL: mysql -u <usuario> -p gestao_riscos < 15_recuperacao_senha.sql
--   TiDB:  mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY \
--                --ssl-ca=<CA> gestao_riscos < 15_recuperacao_senha.sql
-- Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_15.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE usuario
    ADD COLUMN senha_alterada_em DATETIME NULL COMMENT 'Última troca de senha (UTC); tokens anteriores deixam de valer';

CREATE TABLE pergunta_seguranca (
    id_pergunta INT NOT NULL AUTO_INCREMENT COMMENT 'Identificador da pergunta',
    fk_id_usuario INT NOT NULL COMMENT 'Dono da pergunta',
    ordem TINYINT NOT NULL COMMENT 'Posição da pergunta (1 a 3)',
    pergunta VARCHAR(150) NOT NULL COMMENT 'Pergunta escrita pelo próprio usuário',
    resposta_hash VARCHAR(255) NOT NULL COMMENT 'Hash BCrypt da resposta normalizada, nunca texto puro',
    CONSTRAINT pk_pergunta_seguranca PRIMARY KEY (id_pergunta),
    CONSTRAINT fk_pergunta_usuario FOREIGN KEY (fk_id_usuario)
        REFERENCES usuario (id_usuario) ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT uq_pergunta_usuario_ordem UNIQUE (fk_id_usuario, ordem),
    CONSTRAINT ck_pergunta_ordem CHECK (ordem BETWEEN 1 AND 3)
) ENGINE = InnoDB COMMENT = 'Perguntas de segurança para recuperar a senha';

-- conferência
SHOW CREATE TABLE pergunta_seguranca;
SELECT COLUMN_NAME, IS_NULLABLE, COLUMN_TYPE
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'gestao_riscos' AND TABLE_NAME = 'usuario' AND COLUMN_NAME = 'senha_alterada_em';
