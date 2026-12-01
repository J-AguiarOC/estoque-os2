#!/usr/bin/env bash
# Gera um dump compactado do banco e remove backups com mais de 14 dias.
# Uso: BACKUP_DIR=/backup ./scripts/backup.sh
set -euo pipefail
cd "$(dirname "$0")/.."

set -a; . ./.env; set +a          # carrega DB_USER e demais variáveis

DEST="${BACKUP_DIR:-/backup}"
mkdir -p "$DEST"
ARQUIVO="$DEST/estoque_$(date +%F_%H%M).sql.gz"

docker compose exec -T db pg_dump -U "$DB_USER" estoque | gzip > "$ARQUIVO"
find "$DEST" -name 'estoque_*.sql.gz' -mtime +14 -delete

echo "Backup gerado: $ARQUIVO"
