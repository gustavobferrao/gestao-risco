-- =====================================================================
-- 15 - RECUPERAÇÃO DE SENHA ("esqueci a senha")
-- ---------------------------------------------------------------------
-- Cada pedido gera um link de uso único que vence em pouco tempo.
--   - token_hash guarda só o SHA-256 do token (64 caracteres hex): quem
--     ler o banco não consegue montar um link válido;
--   - expira_em: depois disso o link não vale mais (padrão 30 minutos);
--   - usado_em: preenchido quando a senha é trocada ou quando um pedido
--     mais novo invalida este. Link usado não vale de novo;
--   - criado_em: base do limite de pedidos por usuário e por hora.
--
-- Roda igual no MySQL (local) e no TiDB Cloud (produção). Rode uma vez só,
-- e no TiDB ANTES do deploy da API (a produção usa JPA_DDL_AUTO=none).
--   MySQL: mysql -u <usuario> -p gestao_riscos < 15_redefinicao_senha.sql
--   TiDB:  mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY \
--                --ssl-ca=<CA> gestao_riscos < 15_redefinicao_senha.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS redefinicao_senha (
    id_redefinicao INT          NOT NULL AUTO_INCREMENT,
    fk_id_usuario  INT          NOT NULL,
    token_hash     CHAR(64)     NOT NULL COMMENT 'SHA-256 (hex) do token enviado por e-mail; o token em si nunca é gravado',
    expira_em      DATETIME     NOT NULL,
    usado_em       DATETIME     NULL COMMENT 'Preenchido ao trocar a senha ou ao ser substituído por um pedido mais novo',
    criado_em      DATETIME     NOT NULL,
    PRIMARY KEY (id_redefinicao),
    UNIQUE INDEX uq_redefinicao_token_hash (token_hash),
    INDEX idx_redefinicao_usuario_criado (fk_id_usuario, criado_em),
    INDEX idx_redefinicao_criado (criado_em),
    CONSTRAINT fk_redefinicao_usuario FOREIGN KEY (fk_id_usuario)
        REFERENCES usuario (id_usuario) ON DELETE CASCADE
);

-- Conferência
SHOW CREATE TABLE redefinicao_senha;
