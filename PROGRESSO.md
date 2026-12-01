# Progresso

## Etapa 1: Estabilização (concluída)
- `mvn test` verde; a aplicação sobe em dev e no Docker.
- `AUDITORIA.md` gerado (35 itens). O item de gravidade alta (#1, força bruta no login) foi corrigido em `acbfcf4`.

## Etapa 2: Segurança e dados (concluída em 2026-12-01, branch `etapa2/seguranca-dados`)

| Item | Commit | O que mudou |
|------|--------|-------------|
| 1. Custo oculto | `bd2edc2` | Campos `@Custo` só são serializados para ADMIN e ESTOQUE (lista branca em `security/VisibilidadeCusto`). VENDAS e qualquer perfil novo (o CAIXA) não recebem `precoCusto` nem preço e valor das movimentações. |
| 2. Senha forte | `4f863b8` | `security/PoliticaSenha`: de 10 caracteres a 72 bytes, com minúscula, maiúscula e número, fora da lista de senhas comuns e sem conter o login. Vale para criar e para redefinir; a falha devolve 400 com `erros.senha`. |
| 3. Limite de login | `acbfcf4` (etapa 1) | Já existia: 5 falhas por login+IP ou 20 por IP → 429 por 15 min. |
| 4. Auditoria | `d41551d` | Migração `V3__auditoria.sql`. Registra o cancelamento de OS, a alteração de preço do produto e o preço manual em item de OS, na mesma transação da ação. Consulta em `GET /api/auditoria` (só ADMIN). |

Testes: 79, sem falhas (eram 42 no início da etapa 1). Também conferido com `curl` na aplicação em dev: VENDAS não recebe `precoCusto`, senha fraca dá 400 e o cancelamento aparece na auditoria com o login de quem cancelou.

### Decisões
- **Custo pela serialização (Jackson), não por controller.** Um DTO novo com custo só precisa de `@Custo`. A lista branca falha fechada: o perfil CAIXA da etapa 4 já nasce sem ver o custo.
- **Movimentações:** `precoUnitario` e `valorTotal` ficam ocultos em todas as linhas para quem não vê custo, porque ENTRADA (e saída manual) pode estar a preço de custo.
- **Bootstrap do admin** continua aceitando 8 ou mais caracteres (`admin123` em dev). A política forte vale para os usuários criados ou redefinidos pela API. Troque a senha do admin pela API depois da primeira subida.
- **Sem limite de login global por usuário:** ele permitiria a qualquer pessoa trancar o `admin` de fora.
- **Auditoria** grava o login como texto, sem FK, e a coluna `acao` não tem CHECK, para o PDV acrescentar ações sem nova migração.

### Pendências que passam para as próximas etapas
- Etapa 4: a política de quem pode mudar o preço ou dar desconto (AUDITORIA #13); auditar o cancelamento de venda, a devolução e o desconto acima do limite (basta acrescentar ao enum `AcaoAuditada`); dar ao perfil CAIXA as rotas no `SecurityConfig`.
- Movimentações de estoque ainda não guardam o usuário (AUDITORIA #21, parcial).

## Próximo passo
Etapa 3 (produto ampliado). Antes, confirmar com o cliente se a loja vende por peso ou por metro (escopo do PDV, seção 10, pergunta 1).
