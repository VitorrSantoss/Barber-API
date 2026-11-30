-- ─────────────────────────────────────────────────────────────────────────
-- Usuário próprio da aplicação, para hospedagens SEM o docker-compose deste
-- repositório (no compose, o MySQL já cria esse usuário a partir do .env).
--
-- A aplicação NÃO deve usar root. Este usuário só enxerga o schema
-- "barbearia" (o Flyway precisa de DDL nele para aplicar as migrations).
--
-- Rode como root, trocando a senha por uma forte e nova:
--   mysql -u root -p < scripts/criar_usuario_banco.sql
-- Depois use DB_USERNAME=barbearia_app e DB_PASSWORD=<a senha> na API.
-- ─────────────────────────────────────────────────────────────────────────
CREATE DATABASE IF NOT EXISTS barbearia CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'barbearia_app'@'%' IDENTIFIED BY 'TROQUE-POR-UMA-SENHA-FORTE';

GRANT ALL PRIVILEGES ON barbearia.* TO 'barbearia_app'@'%';
-- schema descartável usado por scripts/backup/testar-restauracao.sh
GRANT ALL PRIVILEGES ON barbearia_teste_restauracao.* TO 'barbearia_app'@'%';

FLUSH PRIVILEGES;
