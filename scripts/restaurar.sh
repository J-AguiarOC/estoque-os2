#!/usr/bin/env bash
# Restaura um backup gerado por scripts/backup.sh. APAGA o banco atual e o substitui pelo do arquivo.
# Uso: ./scripts/restaurar.sh /backup/estoque_2026-12-02_0300.sql.gz
# Pede para digitar RESTAURAR antes de apagar (ou CONFIRMAR=sim, para rodar sem perguntar).
# Antes de apagar, gera um backup do estado atual (em BACKUP_DIR, padrão /backup); se algo falhar
# depois disso, o script mostra esse arquivo e o comando para voltar a ele.
# Outro .env ou outro projeto do compose: ENV_FILE e COMPOSE_PROJECT_NAME, como no backup.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

ARQUIVO="${1:?Uso: scripts/restaurar.sh ARQUIVO.sql.gz}"
[ -f "$ARQUIVO" ] || { echo "Arquivo não encontrado: $ARQUIVO" >&2; exit 1; }
gzip -t "$ARQUIVO" || { echo "Arquivo corrompido (gzip): $ARQUIVO" >&2; exit 1; }

# Trabalha numa cópia: o backup de segurança do passo 1 apaga os arquivos com mais de 14 dias da pasta,
# e o arquivo a restaurar pode ser um deles.
COPIA=$(umask 077; mktemp)
trap 'rm -f "$COPIA"' EXIT
cp "$ARQUIVO" "$COPIA"

ENV_FILE="${ENV_FILE:-.env}"
set -a; . "$ENV_FILE"; set +a
dc() { docker compose --env-file "$ENV_FILE" "$@"; }

if [ "${CONFIRMAR:-}" != "sim" ]; then
  echo "O banco 'estoque' será APAGADO e substituído por: $ARQUIVO"
  read -r -p "Digite RESTAURAR para continuar: " resposta
  [ "$resposta" = "RESTAURAR" ] || { echo "Cancelado."; exit 1; }
fi

echo "1/5 Backup de segurança do estado atual"
SAIDA_BACKUP=$(bash ./scripts/backup.sh)
echo "$SAIDA_BACKUP"
SEGURANCA=$(sed -n 's/^Backup gerado: \(.*\) ([^)]*)$/\1/p' <<<"$SAIDA_BACKUP")

falhou() {
  echo >&2
  echo "FALHOU: o banco pode estar vazio ou incompleto e a aplicação está parada." >&2
  echo "O estado de antes da restauração está em: $SEGURANCA" >&2
  echo "Para voltar a ele: CONFIRMAR=sim scripts/restaurar.sh \"$SEGURANCA\"" >&2
}
trap falhou ERR

echo "2/5 Parando a aplicação (ninguém grava durante a restauração)"
dc stop app

echo "3/5 Recriando o banco vazio"
dc exec -T db psql -U "$DB_USER" -d postgres -v ON_ERROR_STOP=1 -q \
  -c 'DROP DATABASE IF EXISTS estoque WITH (FORCE)' \
  -c 'CREATE DATABASE estoque'

echo "4/5 Carregando o backup (numa transação: ou entra inteiro, ou nada)"
gunzip -c "$COPIA" | dc exec -T db psql -U "$DB_USER" -d estoque -v ON_ERROR_STOP=1 -q --single-transaction > /dev/null

echo "5/5 Subindo a aplicação"
dc up -d --wait app

echo "Restaurado: $ARQUIVO"
