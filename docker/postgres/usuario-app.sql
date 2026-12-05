-- Usuário da aplicação (AUDITORIA #12): só lê e grava dados. Quem cria e altera tabelas (Flyway), faz
-- backup e restaura é o dono do banco (DB_USER). Variáveis do psql: app e senha (DB_APP_USER e
-- DB_APP_PASSWORD do .env) e dono (POSTGRES_USER = DB_USER).
-- Idempotente: roda na criação do volume (01-usuario-app.sh), depois de cada restauração e, numa instalação
-- antiga, uma vez por scripts/usuario-app.sh. Também mantém a senha igual à do .env.

-- o usuário da aplicação não pode ser o dono: o ALTER ROLE abaixo tiraria o superusuário dele
SELECT (:'app' = :'dono') AS mesmo_usuario \gset
\if :mesmo_usuario
DO $$ BEGIN RAISE EXCEPTION 'DB_APP_USER precisa ser diferente de DB_USER (o dono do banco)'; END $$;
\endif

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'app', :'senha')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app') \gexec
SELECT format('ALTER ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD %L',
              :'app', :'senha') \gexec

SELECT format('GRANT CONNECT ON DATABASE %I TO %I', current_database(), :'app') \gexec
GRANT USAGE ON SCHEMA public TO :"app";
REVOKE CREATE ON SCHEMA public FROM PUBLIC;

-- o que já existe (instalação antiga ou backup restaurado) ...
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO :"app";
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO :"app";
-- ... e o que o Flyway (rodando como dono) criar depois
ALTER DEFAULT PRIVILEGES FOR ROLE :"dono" IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"app";
ALTER DEFAULT PRIVILEGES FOR ROLE :"dono" IN SCHEMA public
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO :"app";
