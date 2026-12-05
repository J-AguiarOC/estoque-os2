#!/usr/bin/env bash
# Roda a suíte do Maven contra um PostgreSQL de verdade (AUDITORIA #6), não só contra o H2.
# Sobe um container descartável com a mesma imagem do docker-compose.yml, numa porta livre do
# 127.0.0.1, e o apaga no fim, passe ou falhe. Não toca em nenhum projeto do compose nem em volume.
# Uso: bash scripts/testes-postgres.sh                 (suíte inteira)
#      bash scripts/testes-postgres.sh -Dtest=VendaIntegrationTest   (argumentos vão para o mvn)
# Os testes de migração (MigracaoV*Test) continuam no H2 deles: conferem o SQL antigo, não o banco.
set -euo pipefail
cd "$(dirname "$0")/.."

# mesma imagem (versão e digest) da produção: o teste vale para o banco que vai para a loja
IMAGEM=$(sed -n 's/^ *image: *\(postgres:[^ ]*\).*/\1/p' docker-compose.yml | head -n 1)
[ -n "$IMAGEM" ] || { echo "Imagem do PostgreSQL não encontrada no docker-compose.yml" >&2; exit 1; }

NOME="estoque-testes-pg-$$"
SENHA="teste-$$-$RANDOM"
trap 'docker rm -f "$NOME" > /dev/null 2>&1 || true' EXIT

echo "Subindo $IMAGEM ($NOME)..."
docker run -d --name "$NOME" -p 127.0.0.1::5432 \
  -e POSTGRES_DB=estoque_teste -e POSTGRES_USER=teste -e POSTGRES_PASSWORD="$SENHA" \
  -e TZ=America/Sao_Paulo "$IMAGEM" > /dev/null

# pg_isready no socket local responde antes do fim do initdb; pela porta TCP, só quando está pronto
for _ in $(seq 1 60); do
  docker exec "$NOME" pg_isready -h 127.0.0.1 -U teste -d estoque_teste > /dev/null 2>&1 && break
  sleep 1
done
docker exec "$NOME" pg_isready -h 127.0.0.1 -U teste -d estoque_teste > /dev/null \
  || { echo "O PostgreSQL não ficou pronto em 60 s" >&2; docker logs "$NOME" >&2; exit 1; }

PORTA=$(docker port "$NOME" 5432/tcp | head -n 1 | sed 's/.*://')
echo "PostgreSQL pronto na porta $PORTA. Rodando os testes..."

# Variáveis de ambiente valem mais que o application.yml (perfil dev dos testes) e chegam ao fork do surefire.
SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$PORTA/estoque_teste" \
SPRING_DATASOURCE_USERNAME=teste \
SPRING_DATASOURCE_PASSWORD="$SENHA" \
  mvn test "$@"
