#!/usr/bin/env bash
# Gera um dump compactado do banco e remove backups com mais de 14 dias.
# Uso: BACKUP_DIR=/backup ./scripts/backup.sh
# Outro .env ou outro projeto do compose (ex.: um banco de teste):
#   ENV_FILE=.env.teste COMPOSE_PROJECT_NAME=estoque-teste BACKUP_DIR=/tmp/bk ./scripts/backup.sh
# Para restaurar: scripts/restaurar.sh
set -euo pipefail
umask 077                              # o dump tem hashes de senha e todos os dados: só o dono lê
cd "$(dirname "$0")/.."

# O .env não é carregado como shell (AUDITORIA #56): uma senha com $, aspas ou ; quebraria o script ou
# viraria comando. O compose lê o arquivo; o usuário do banco vem do ambiente do container.
ENV_FILE="${ENV_FILE:-.env}"

DEST="${BACKUP_DIR:-/backup}"
mkdir -p "$DEST"
ARQUIVO="$DEST/estoque_$(date +%F_%H%M%S).sql.gz"

# Grava num arquivo temporário e só renomeia se o dump terminou e o gzip está íntegro:
# um backup que falhou no meio nunca fica com cara de backup bom.
trap 'rm -f "$ARQUIVO.parcial"' EXIT
docker compose --env-file "$ENV_FILE" exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" --no-owner estoque' \
  | gzip > "$ARQUIVO.parcial"
gzip -t "$ARQUIVO.parcial"
mv "$ARQUIVO.parcial" "$ARQUIVO"

# SEM_LIMPEZA=1: o restaurar.sh usa, para não apagar o arquivo antigo que está restaurando
[ "${SEM_LIMPEZA:-}" = 1 ] || find "$DEST" -name 'estoque_*.sql.gz' -mtime +14 -delete

echo "Backup gerado: $ARQUIVO ($(du -h "$ARQUIVO" | cut -f1))"
