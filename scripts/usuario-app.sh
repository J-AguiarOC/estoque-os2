#!/usr/bin/env bash
# Cria (ou atualiza) o usuário da aplicação no banco e as permissões dele (docker/postgres/usuario-app.sql).
# Necessário uma vez numa instalação feita antes da separação dono × aplicação (AUDITORIA #12); a
# restauração (restaurar.sh) também o chama. Idempotente.
# Uso: ./scripts/usuario-app.sh   (ENV_FILE e COMPOSE_PROJECT_NAME como no backup.sh)
# O .env não é lido aqui: usuário e senha vêm do ambiente do container do banco, que o compose montou.
set -euo pipefail
cd "$(dirname "$0")/.."
ENV_FILE="${ENV_FILE:-.env}"
docker compose --env-file "$ENV_FILE" exec -T db sh -c \
  'psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v app="$DB_APP_USER" -v senha="$DB_APP_PASSWORD" -v dono="$POSTGRES_USER" -f /etc/estoque/usuario-app.sql'
echo "Usuário da aplicação e permissões conferidos."
