-- =====================================================================
-- 13 - LOGIN COM GOOGLE
-- ---------------------------------------------------------------------
-- Quem entra pelo Google não tem CPF, telefone nem senha: o Google só
-- informa nome, e-mail e um identificador fixo da conta (o "sub").
--   - cpf, telefone e senha_hash passam a aceitar NULL. Os CHECKs atuais
--     continuam valendo: valor nulo passa no CHECK, e o UNIQUE do CPF
--     aceita vários nulos;
--   - google_sub guarda o identificador da conta Google. O e-mail da conta
--     pode mudar; o sub, não;
--   - todo usuário precisa ter um jeito de entrar: senha ou Google.
-- O cadastro com senha (e CPF e telefone obrigatórios) continua igual.
--
-- Roda igual no MySQL (local) e no TiDB Cloud (produção). Rode uma vez só,
-- e no TiDB ANTES do deploy da API (a produção usa JPA_DDL_AUTO=none).
--   MySQL: mysql -u <usuario> -p gestao_riscos < 13_login_google.sql
--   TiDB:  mysql -h <host> -P 4000 -u "<prefixo>.root" -p --ssl-mode=VERIFY_IDENTITY \
--                --ssl-ca=<CA> gestao_riscos < 13_login_google.sql
-- Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_13.sql
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4;

ALTER TABLE usuario
    MODIFY cpf CHAR(11) NULL COMMENT 'CPF somente com dígitos (11); NULL para quem entrou pelo Google';

ALTER TABLE usuario
    MODIFY telefone VARCHAR(15) NULL COMMENT 'Telefone (somente dígitos, com DDD); NULL para quem entrou pelo Google';

ALTER TABLE usuario
    MODIFY senha_hash VARCHAR(255) NULL COMMENT 'Hash da senha (bcrypt), nunca texto puro; NULL para quem só entra pelo Google';

ALTER TABLE usuario
    ADD COLUMN google_sub VARCHAR(64) NULL COMMENT 'Identificador fixo da conta Google (claim sub do ID token)';

ALTER TABLE usuario
    ADD UNIQUE INDEX uq_usuario_google_sub (google_sub);

ALTER TABLE usuario
    ADD CONSTRAINT ck_usuario_forma_login CHECK (senha_hash IS NOT NULL OR google_sub IS NOT NULL);

-- Conferência: as quatro colunas e o novo índice
SELECT COLUMN_NAME, IS_NULLABLE, COLUMN_TYPE
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'gestao_riscos' AND TABLE_NAME = 'usuario'
   AND COLUMN_NAME IN ('cpf', 'telefone', 'senha_hash', 'google_sub');
