#!/usr/bin/env bash
# Testes dos scripts de operação com um "docker" e um "curl" falsos no PATH (sem Docker, sem API).
# Uso: bash scripts/teste-scripts.sh   (roda backup.sh, restaurar.sh e dados-demo.sh contra os falsos)
set -uo pipefail
REPO="${1:-$(cd "$(dirname "$0")/.." && pwd)}"
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
FALHAS=0
ok()  { echo "ok   - $1"; }
nok() { echo "FAIL - $1"; FALHAS=$((FALHAS + 1)); }

mkdir -p "$T/proj" "$T/bin" "$T/bk"
cp -r "$REPO/scripts" "$T/proj/"
printf 'DB_USER=u\nDB_PASSWORD=p\n' > "$T/proj/.env"
cat > "$T/bin/docker" <<'EOF'
#!/usr/bin/env bash
case "$*" in
  *pg_dump*) echo "-- dump falso" ;;
  *"CREATE DATABASE"*) [ -n "${FALHAR_CREATE:-}" ] && exit 1 ;;
  *single-transaction*) cat > /dev/null; [ -n "${FALHAR_LOAD:-}" ] && exit 3 ;;
  *) cat > /dev/null ;;
esac
exit 0
EOF
cat > "$T/bin/curl" <<'EOF'
#!/usr/bin/env bash
# health: ok; POSTs: grava o corpo e responde 201 (usuário) ou 409 (produtos)
for a in "$@"; do case "$a" in *actuator/health) exit 0 ;; esac; done
corpo=$(cat)
case "$*" in
  */api/usuarios*) printf '%s\n' "$corpo" > "$CORPO_USUARIO"; printf '{"id":1}\n201' ;;
  *) printf '{}\n409' ;;
esac
EOF
chmod +x "$T/bin/docker" "$T/bin/curl"
export PATH="$T/bin:$PATH" BACKUP_DIR="$T/bk" CONFIRMAR=sim

# 1) falha no passo 3 (dentro da função dc) mostra o backup de segurança e como voltar
echo "-- dump antigo" | gzip > "$T/bk/estoque_2026-11-10_030000.sql.gz"
SAIDA=$(FALHAR_CREATE=1 bash "$T/proj/scripts/restaurar.sh" "$T/bk/estoque_2026-11-10_030000.sql.gz" 2>&1 < /dev/null)
st=$?
if [ $st -ne 0 ] && grep -q "FALHOU" <<<"$SAIDA" && grep -q "Para voltar a ele" <<<"$SAIDA"; then
  ok "falha no passo 3 avisa e mostra como voltar"
else nok "falha no passo 3 avisa e mostra como voltar (exit $st): $SAIDA"; fi
[ "$(grep -c FALHOU <<<"$SAIDA")" -le 1 ] && ok "aviso aparece uma vez só" || nok "aviso repetido"

# 1b) falha no passo 4 (dentro do pipe) avisa uma vez
SAIDA=$(FALHAR_LOAD=1 bash "$T/proj/scripts/restaurar.sh" "$T/bk/estoque_2026-11-10_030000.sql.gz" 2>&1 < /dev/null)
st=$?
[ $st -ne 0 ] && [ "$(grep -c FALHOU <<<"$SAIDA")" -eq 1 ] && ok "falha no passo 4 avisa uma vez" || nok "passo 4 (exit $st): $SAIDA"

# 2) restaurar um backup de 20 dias não apaga o próprio arquivo
rm -f "$T"/bk/*
ANTIGO="$T/bk/estoque_2026-11-10_030000.sql.gz"
echo "-- dump antigo" | gzip > "$ANTIGO"
touch -d "20 days ago" "$ANTIGO"
SAIDA=$(bash "$T/proj/scripts/restaurar.sh" "$ANTIGO" 2>&1 < /dev/null); st=$?
[ $st -eq 0 ] && grep -q "^Restaurado" <<<"$SAIDA" && ok "restauração normal termina" || nok "restauração normal (exit $st): $SAIDA"
grep -q FALHOU <<<"$SAIDA" && nok "sucesso não pode avisar FALHOU" || ok "sucesso não avisa FALHOU"
[ -f "$ANTIGO" ] && ok "backup de 20 dias continua na pasta" || nok "backup de 20 dias foi apagado"

# 3) backup.sh sozinho continua limpando os antigos
SAIDA=$(bash "$T/proj/scripts/backup.sh" 2>&1); st=$?
[ $st -eq 0 ] && [ ! -f "$ANTIGO" ] && ok "backup.sh comum ainda apaga os de mais de 14 dias" || nok "retenção do backup.sh (exit $st)"

# 4) dados-demo.sh fora de localhost: senha com aspas e barra vira JSON válido e não aparece na saída
export CORPO_USUARIO="$T/corpo.json"
SENHA='S3nh@"forte\x'
SAIDA=$(API=https://homolog.exemplo CONFIRMAR_PRODUCAO=sim CAIXA_SENHA="$SENHA" bash "$T/proj/scripts/dados-demo.sh" 2>&1); st=$?
[ $st -eq 0 ] && ok "dados-demo termina" || nok "dados-demo (exit $st): $SAIDA"
grep -qF 'S3nh@' <<<"$SAIDA" && nok "senha aparece na saída" || ok "senha não aparece na saída"
if ! command -v python >/dev/null; then echo "pulado - JSON do usuário (sem python)"
elif python -c 'import json,sys; d=json.load(open(sys.argv[1], encoding="utf-8")); sys.exit(0 if d["senha"]==sys.argv[2] else 1)' "$CORPO_USUARIO" "$SENHA" 2>/dev/null; then
  ok "corpo do usuário é JSON válido com a senha exata"
else nok "corpo do usuário: $(cat "$CORPO_USUARIO" 2>/dev/null)"; fi

echo "falhas: $FALHAS"
exit $FALHAS
