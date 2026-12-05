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

# Trabalha numa cópia privada: o arquivo original fica intacto mesmo que algo mexa na pasta de backups.
COPIA=$(umask 077; mktemp)
AVISAR=""
CONCLUIDO=""
# Um só aviso de falha, na saída (EXIT): o trap ERR não vale dentro de funções como dc() sem set -E,
# e com set -E dispararia de novo em cada subshell do pipe.
trap 'rm -f "$COPIA"; [ -z "$AVISAR" ] || [ -n "$CONCLUIDO" ] || falhou' EXIT
cp "$ARQUIVO" "$COPIA"

# O .env não é carregado como shell (AUDITORIA #56): uma senha com $, aspas ou ; quebraria o script ou
# viraria comando. O compose lê o arquivo; o usuário do banco vem do ambiente do container.
ENV_FILE="${ENV_FILE:-.env}"
export ENV_FILE
dc() { docker compose --env-file "$ENV_FILE" "$@"; }

if [ "${CONFIRMAR:-}" != "sim" ]; then
  echo "O banco 'estoque' será APAGADO e substituído por: $ARQUIVO"
  read -r -p "Digite RESTAURAR para continuar: " resposta
  [ "$resposta" = "RESTAURAR" ] || { echo "Cancelado."; exit 1; }
fi

echo "1/6 Backup de segurança do estado atual"
# SEM_LIMPEZA: a retenção de 14 dias apagaria o arquivo a restaurar, se ele for antigo
SAIDA_BACKUP=$(SEM_LIMPEZA=1 bash ./scripts/backup.sh)
echo "$SAIDA_BACKUP"

falhou() {
  echo >&2
  echo "FALHOU: o banco pode estar vazio ou incompleto e a aplicação está parada." >&2
  echo "O estado de antes da restauração está em: $SEGURANCA" >&2
  echo "Para voltar a ele: CONFIRMAR=sim scripts/restaurar.sh \"$SEGURANCA\"" >&2
}
SEGURANCA=$(sed -n 's/^Backup gerado: \(.*\) ([^)]*)$/\1/p' <<<"$SAIDA_BACKUP")
AVISAR=1 # daqui em diante, qualquer saída sem CONCLUIDO avisa (ver o trap EXIT acima)

echo "2/6 Parando a aplicação (ninguém grava durante a restauração)"
dc stop app

echo "3/6 Recriando o banco vazio"
dc exec -T db sh -c 'psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 -q \
  -c "DROP DATABASE IF EXISTS estoque WITH (FORCE)" -c "CREATE DATABASE estoque"'

echo "4/6 Carregando o backup (numa transação: ou entra inteiro, ou nada)"
gunzip -c "$COPIA" | dc exec -T db sh -c 'psql -U "$POSTGRES_USER" -d estoque -v ON_ERROR_STOP=1 -q --single-transaction' > /dev/null

echo "5/6 Permissões do usuário da aplicação (o backup pode ser de antes dele)"
bash ./scripts/usuario-app.sh

echo "6/6 Subindo a aplicação"
dc up -d --wait app

CONCLUIDO=1
echo "Restaurado: $ARQUIVO"
