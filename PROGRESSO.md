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

## Etapa 3: Produto ampliado (em andamento, branch `etapa3/quantidades-decimais`)

### Quantidades decimais e unidade de medida (concluído em 2026-12-01)
- Migração `V4__quantidades_decimais.sql`: saldo, mínimo, quantidades de item de OS e de movimentação e `saldo_apos` passam de `INTEGER` para `NUMERIC(15,3)`. A conversão não perde dado (`n` vira `n.000`; testado com o maior `INTEGER` em `MigracaoV4Test`). Coluna `produtos.unidade` (`UN, KG, G, M, L`) com CHECK; produtos existentes viram `UN`.
- `util/Quantidade` (3 casas, recusa mais em vez de arredondar) e `model/UnidadeMedida` (`UN` e `G` inteiras).
- A regra de unidade fica no domínio (`Produto.validarQuantidade`), usada por `baixar`/`repor` e pelo item de OS.
- `valorTotal` da movimentação, `subtotal` do item e valores do relatório de estoque são arredondados a 2 casas (`Dinheiro.de`, HALF_UP).
- Respostas trazem `unidade`; CSV do valor do estoque ganhou a coluna "Unidade".
- Testes: 102, sem falhas (eram 79).

### Decisões
- **3 casas** cobrem grama, milímetro e mililitro. 12 dígitos inteiros sobram em relação ao antigo `INTEGER`.
- **Unidade omitida ao atualizar mantém a atual**, para um cliente antigo não transformar um produto KG em UN sem querer. Ao criar, o padrão é `UN`.
- **Mudar para unidade inteira** com saldo ou mínimo fracionado dá 422.

### Antes do deploy em produção
- Rodar `scripts/backup.sh`. No PostgreSQL o `ALTER ... TYPE` reescreve as tabelas com lock exclusivo (segundos no volume atual): aplicar fora do horário de uso.
- A V4 foi testada no H2 e num PostgreSQL 16 descartável (`MigracaoV4Test` com `-Dmigracao.url=jdbc:postgresql://...`): dados preservados e CHECK mantidos. Ainda vale testar sobre uma cópia do banco de produção antes do deploy.

## Etapa 4: Vendas e caixa (em andamento, branch `etapa4/caixa`, criada a partir de `etapa3/quantidades-decimais`)

### 4B. Caixa e perfil CAIXA (concluído em 2026-12-01)

| Commit | O que mudou |
|--------|-------------|
| `66febfa` | Migração `V5__caixa.sql`: perfil CAIXA no CHECK de `usuarios`, tabelas `caixas`, `movimentos_caixa` e `conferencias_caixa`. Entidade `Caixa` com as regras; enum `FormaPagamento` (`DINHEIRO, PIX, DEBITO, CREDITO`). |
| `8d13292` | `CaixaService` e `/api/caixas`: abrir, sangria, suprimento, fechar, listar, detalhe e `atual`. |
| `9bf21e2` | Permissões da seção 5 do escopo no `SecurityConfig`. |

Regras, cada uma com teste (`CaixaTest`, `CaixaIntegrationTest`, `PerfilCaixaIntegrationTest`):
- Abertura com fundo de troco ≥ 0. **Um caixa aberto por operador**: 409 na aplicação e UNIQUE em `operador_aberto_id` no banco. Testado com 8 aberturas simultâneas (uma só conclui) e com INSERT direto.
- Sangria e suprimento com valor > 0 e motivo obrigatório. A sangria não passa do dinheiro em caixa (422).
- O fechamento grava as 4 formas: esperado, contado e diferença (`contado - esperado`), além dos totais, de quem fechou e da observação. Forma não informada = 0; forma repetida = 400. Caixa fechado é imutável (422).
- Posse: o operador só vê e opera o próprio caixa (o alheio responde 404). O ADMIN opera e fecha qualquer um. VENDAS consulta todos e opera só o próprio. O perfil CAIXA lista só os próprios, mesmo passando `?operador=`.
- Permissões: CAIXA consulta produtos sem custo e não acessa OS, cadastro, movimentação manual, usuários, auditoria nem relatórios. ESTOQUE é barrado em `/api/caixas` e `/api/vendas`. Cancelar e devolver venda é só do ADMIN; relatórios de vendas, só ADMIN e VENDAS.

Testes: 139, sem falhas (eram 102).

### Decisões
- **Dinheiro esperado** = fundo + suprimentos - sangrias + vendas em dinheiro (líquidas de troco). Nas demais formas, o esperado é a soma das vendas na forma. Até a 4C não há vendas: `CaixaService.vendasPorForma` devolve vazio e é o único ponto a preencher.
- **Fechamento cego**: esperado e diferença só aparecem na resposta depois do fechamento. A mensagem de sangria recusada não informa o saldo.
- **Trava do caixa** (`findByIdForUpdate`) em sangria, suprimento e fechamento. A venda da 4C deve travar a mesma linha, para não entrar venda num caixa que está sendo fechado.
- **ADMIN fecha caixa alheio** (operador que foi embora sem fechar): `fechadoPor` guarda quem fechou.
- **CAIXA e relatórios de vendas**: por enquanto o CAIXA vê só o próprio fechamento, em `GET /api/caixas/{id}`. `/api/relatorios/vendas/**` fica para ADMIN e VENDAS. Liberar ao CAIXA só quando o filtro por operador existir (etapa 6).
- Rotas `/api/vendas/**` já protegidas por perfil, antes de existirem, para a 4C nascer com a barreira.

### Pendências
- 4C: `POST /api/vendas` exige caixa aberto e trava o caixa; preencher `vendasPorForma`; limite de desconto e alteração de preço só ADMIN (AUDITORIA #13).
- A V5 foi testada só no H2. Antes do deploy, rodar contra um PostgreSQL descartável.
- Etapa 3: o código de barras ainda falta e entra como **V6**, a partir desta branch (a V5 já é do caixa).

## Próximo passo
Código de barras no produto (etapa 3, migração V6) ou a etapa 4C (venda atômica), a partir de `etapa4/caixa`.
