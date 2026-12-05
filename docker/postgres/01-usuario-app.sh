#!/bin/sh
# Roda uma vez, quando o volume do banco é criado (docker-entrypoint-initdb.d): cria o usuário da aplicação.
# Numa instalação que já existia antes dele, use scripts/usuario-app.sh.
set -eu
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -v app="$DB_APP_USER" -v senha="$DB_APP_PASSWORD" -v dono="$POSTGRES_USER" \
  -f /etc/estoque/usuario-app.sql
