#!/usr/bin/env bash
# Dados de demonstração do PDV, criados pela API. Só para dev e homologação: NUNCA em produção.
# - 6 produtos de loja de fixadores: 5 com código de barras EAN-13 de uso interno (prefixo 2,
#   reservado pelo GS1 para a própria loja, sem colidir com produto real) e 1 sem código;
# - estoque inicial de cada um (a fita veda-rosca fica com pouco, para o teste de falta);
# - o operador de caixa "caixa1".
# A página de etiquetas e o roteiro de teste estão em docs/demo-pdv.html.
#
# Uso, com a API no ar (mvn spring-boot:run):
#   bash scripts/dados-demo.sh
#   API=http://localhost:8080 ADMIN_SENHA=outra bash scripts/dados-demo.sh
# Rodar de novo não duplica nada: o que já existe é mantido como está (409).
# Fora de localhost (ex.: homologação), exige CONFIRMAR_PRODUCAO=sim e CAIXA_SENHA própria.
set -euo pipefail

API="${API:-http://localhost:8080}"
ADMIN="${ADMIN:-admin}"
ADMIN_SENHA="${ADMIN_SENHA:-admin123}"
CAIXA_LOGIN="${CAIXA_LOGIN:-caixa1}"

if [[ "$API" =~ ^https?://(localhost|127\.0\.0\.1)(:[0-9]+)?(/|$) ]]; then
  CAIXA_SENHA="${CAIXA_SENHA:-Balcao2026x}" # senha do roteiro de demonstração, só na máquina local
  SENHA_VISIVEL="$CAIXA_SENHA"
else
  if [ "${CONFIRMAR_PRODUCAO:-}" != "sim" ]; then
    echo "Recusado: $API não é local. Estes dados criam produtos e um operador de caixa de demonstração." >&2
    echo "Para rodar mesmo assim (ex.: homologação), use CONFIRMAR_PRODUCAO=sim e CAIXA_SENHA=<senha forte>." >&2
    exit 1
  fi
  CAIXA_SENHA="${CAIXA_SENHA:?Fora de localhost, defina CAIXA_SENHA (a senha padrão do roteiro é pública)}"
fi

# Credenciais do curl num arquivo só do dono, e não na linha de comando (visível na lista de processos).
CREDENCIAIS=$(umask 077; mktemp)
trap 'rm -f "$CREDENCIAIS"' EXIT
escapar() { local s=${1//\\/\\\\}; printf '%s' "${s//\"/\\\"}"; }
printf 'user = "%s:%s"\n' "$(escapar "$ADMIN")" "$(escapar "$ADMIN_SENHA")" > "$CREDENCIAIS"

STATUS=""
CORPO=""

# POST com o JSON da entrada padrão (o arquivo é UTF-8, então os acentos chegam certos).
post() {
  local resposta
  resposta=$(curl -s -w '\n%{http_code}' -K "$CREDENCIAIS" \
    -H 'Content-Type: application/json; charset=utf-8' --data-binary @- "$API$1")
  STATUS="${resposta##*$'\n'}"
  CORPO="${resposta%$'\n'*}"
}

falhar() {
  echo "ERRO: $1" >&2
  echo "Resposta ($STATUS): $CORPO" >&2
  exit 1
}

# produto SKU "Nome" UNIDADE custo venda mínimo estoque [código]
produto() {
  local sku="$1" nome="$2" unidade="$3" custo="$4" venda="$5" minimo="$6" estoque="$7" codigo="${8:-}"
  local campo_codigo=""
  [ -n "$codigo" ] && campo_codigo=",\"codigoBarras\":\"$codigo\""

  post /api/produtos <<JSON
{"sku":"$sku","nome":"$nome","unidade":"$unidade","precoCusto":$custo,"precoVenda":$venda,"estoqueMinimo":$minimo$campo_codigo}
JSON
  case "$STATUS" in
    201)
      local id
      id=$(sed -E 's/^\{"id":([0-9]+).*/\1/' <<<"$CORPO")
      post "/api/produtos/$id/movimentacoes" <<JSON
{"tipo":"ENTRADA","quantidade":$estoque}
JSON
      [ "$STATUS" = 201 ] || falhar "entrada de estoque de $sku"
      printf '  %-7s %-15s %-32s %8s %s\n' "$sku" "${codigo:-(sem código)}" "$nome" "$estoque" "$unidade"
      ;;
    409) printf '  %-7s já existe: mantido como está\n' "$sku" ;;
    401) falhar "login do admin recusado (confira ADMIN e ADMIN_SENHA)" ;;
    *) falhar "criação do produto $sku" ;;
  esac
}

curl -sf "$API/actuator/health" >/dev/null || { echo "A API não respondeu em $API. Ela está no ar?" >&2; exit 1; }

echo "Produtos (SKU, código de barras, nome, estoque):"
produto PAR-14 "Parafuso sextavado 1/4 x 2 pol" UN 0.40 0.85 50 200 2000000000015
produto BUC-06 "Bucha de nylon 6 mm"            UN 0.05 0.15 100 500 2000000000022
produto FIO-25 "Fio flexível 2,5 mm (metro)"    M  2.60 4.99 20 100 2000000000039
produto PRG-18 "Prego 18x27 com cabeça (kg)"    KG 14.00 22.90 5 15 2000000000046
produto FIT-18 "Fita veda-rosca 18 mm x 10 m"   UN 3.10 6.50 5 3 2000000000053
produto PAR-38 "Parafuso sextavado 3/8 x 3 pol" UN 0.90 1.90 20 100

echo
echo "Operador de caixa:"
post /api/usuarios <<JSON
{"login":"$(escapar "$CAIXA_LOGIN")","nome":"Operador de Caixa","senha":"$(escapar "$CAIXA_SENHA")","perfil":"CAIXA"}
JSON
case "$STATUS" in
  # a senha só aparece na máquina local (a do roteiro, já pública); fora dela, quem rodou já sabe qual é
  201) echo "  $CAIXA_LOGIN / ${SENHA_VISIVEL:-(a de CAIXA_SENHA)} (perfil CAIXA)" ;;
  409) echo "  $CAIXA_LOGIN já existe: mantido como está" ;;
  *) falhar "criação do usuário $CAIXA_LOGIN" ;;
esac

echo
echo "Pronto. Abra a interface (npm run dev em frontend/) e siga o roteiro em docs/demo-pdv.html."
