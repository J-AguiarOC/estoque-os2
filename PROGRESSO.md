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

## Etapa 4: Vendas e caixa (API concluída em 2026-12-01, branch `etapa4/caixa`, criada a partir de `etapa3/quantidades-decimais`)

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

### Pendências do caixa
- ~~4C: venda exige caixa aberto e trava o caixa; preencher `vendasPorForma`~~ (feito na 4C, abaixo).

### 4C. Venda atômica (concluído em 2026-12-01)

| Commit | O que mudou |
|--------|-------------|
| `717fd24` | Migração `V6__vendas.sql`: `vendas`, `itens_venda`, `pagamentos`, `sequencias`. Em `movimentacoes_estoque`, a origem `VENDA` e a coluna `venda_id`. Entidades `Venda`, `ItemVenda`, `Pagamento`. `EstoqueService.aplicar` passa a receber a referência do documento (OS ou venda). |
| `d6d038a` | `VendaService`, `POST /api/vendas` e `GET /api/vendas/{id}`; o fechamento do caixa passa a somar as vendas por forma de pagamento. |

Regras e testes (`VendaTest`, `VendaIntegrationTest`):
- **Tudo ou nada.** A venda exige o caixa aberto do operador (sem ele, 422). Trava o caixa, depois os produtos em ordem de id, antes de lê-los. Falta de estoque dá 422 listando todos os itens que faltam, sem baixar nada (cenário 2). A baixa é por `EstoqueService.aplicar` com origem `VENDA` e `venda_id`.
- **Pagamento.** A soma cobre o total (senão, 422). O troco só sai do dinheiro: PIX e cartão não passam do total, e dinheiro desnecessário é recusado. Pagamento em dinheiro repetido na lista dá 400. Na tabela, `valor` é a parte aplicada à venda (o que o fechamento soma) e `valor_recebido` é o que o cliente entregou.
- **Preço e desconto.** O preço padrão é o do cadastro; um preço diferente só passa do ADMIN (422 para os demais). O desconto vem em reais, por item e na venda. Acima do limite do perfil, só o ADMIN; a comparação é exata, e 10,00 sobre 100,00 passa. Preço manual e desconto acima do limite vão para a auditoria (`PRECO_MANUAL_VENDA`, `DESCONTO_ACIMA_LIMITE`).
- **Número sequencial sem lacunas.** A linha de `sequencias` é atualizada por último, dentro da transação, e uma venda recusada não consome número (testado).
- **Idempotência.** O cabeçalho `Idempotency-Key` é obrigatório. Mesma chave e mesmo conteúdo devolvem 200 com a mesma venda e `Idempotent-Replayed: true`, sem nova baixa (cenário 7). Mesma chave com outro conteúdo, ou de outro operador, dá 409. O hash normaliza os números (50 = 50.00).
- **Concorrência.** 5 caixas vendendo o último item ao mesmo tempo: só uma venda conclui, o saldo fica 0 e o número é 1 (cenário 3). 4 cliques simultâneos com a mesma chave: uma venda só.
  - Teste de mutação: sem a segunda checagem de reenvio (feita depois da trava do caixa), o teste do duplo clique falha. O UNIQUE da chave barra a duplicata, mas o cliente receberia 409 no lugar da venda.
- **Fechamento do caixa.** O dinheiro esperado soma as vendas em dinheiro já sem o troco; as demais formas, a soma das vendas na forma. A sangria passa a contar as vendas em dinheiro.
- **Consulta.** O CAIXA vê só as próprias vendas (as alheias dão 404); ADMIN e VENDAS veem todas.

Testes: 168, sem falhas (eram 139). Os cenários de aceite 2, 3 e 7 do escopo estão cobertos. O cenário 1 está coberto sem o comprovante, que é da etapa 6.

### Decisões (aprovadas em 2026-12-01; o cliente revisa depois)
- **Quem autoriza o desconto acima do limite:** só o ADMIN logado fazendo a venda. A "senha do supervisor" no balcão fica para depois, se o cliente pedir.
- **Limite:** `app.pdv.limite-desconto-percentual.caixa` e `.vendas`, 10% de cada por enquanto (escopo seção 10, em aberto). Perfil sem limite configurado não dá desconto (falha fechada). Na auditoria entra o desconto acima do maior dos limites.
- **Numeração sem lacunas:** o último instante de cada venda, em todos os caixas, fica em fila no contador. Com poucos terminais isso é desprezível.
- **Ordem das travas:** caixa → produtos (id) → contador. A OS trava só produtos e o fechamento só o caixa, então não há deadlock.
- **Movimentação de estoque da venda:** grava o preço praticado do item (bruto, antes dos descontos). Os relatórios de vendas da etapa 6 devem ler das tabelas de venda o valor líquido.
- **Snapshot:** a venda guarda SKU, nome, unidade, preço de tabela e preço praticado.

### Pendências da venda
- ~~4D: cancelamento e devolução~~ (feito na 4D, abaixo).

### 4D. Cancelamento e devolução (concluído em 2026-12-01)

| Commit | O que mudou |
|--------|-------------|
| `06a1411` | Migração `V7__devolucoes.sql`: `devolucoes`, `itens_devolucao`, `reembolsos`; quantidade e valor devolvidos em `itens_venda` e `vendas` (CHECK: nunca mais que o vendido). Domínio em `Venda.cancelar/devolver`. |
| `15ccd08` | `DevolucaoService`, `POST /api/vendas/{id}/cancelar` e `/devolucoes`. Reembolso no caixa, com o fechamento descontando por forma. Comprovante não fiscal em `GET /api/vendas/{id}/comprovante`. |
| `299da73` | `CenariosAceiteIntegrationTest`: um teste por cenário de aceite (1 a 7). |

Regras e testes (`DevolucaoVendaTest`, `DevolucaoIntegrationTest`):
- **Só o ADMIN**, com motivo obrigatório (400 sem ele). CAIXA, VENDAS e ESTOQUE recebem 403, inclusive o operador que fez a venda.
- **A venda nunca é apagada.**
  - O cancelamento devolve tudo o que restava e passa a venda a `CANCELADA`.
  - A devolução parcial não passa do que resta de cada item (422) e respeita a unidade do produto.
  - Venda cancelada não aceita nada.
  - Produto fora da venda dá 422; produto repetido dá 400.
- **Estoque**: cada item volta por `EstoqueService.aplicar` (ENTRADA, origem `VENDA`, `venda_id`), com os produtos travados.
- **Auditoria**: `CANCELAMENTO_VENDA` (status CONCLUIDA → CANCELADA) e `DEVOLUCAO_VENDA` (valor devolvido antes → depois), com o login, o motivo, os itens e o valor.
- **Valor devolvido** = líquido do item:
  - O desconto da venda é rateado em centavos pelo maior resto, e assim nenhum item recebe mais desconto do que vale. Testado com 3 centavos em 6 itens, caso em que arredondar cada parte furaria o total.
  - A última unidade de um item leva o que falta: 29,00 em 3 devoluções dá 9,67 + 9,67 + 9,66.
- **Reembolso**:
  - A soma dos reembolsos é exatamente o valor devolvido, e nenhuma forma devolve mais do que foi paga nela.
  - Sem reembolso informado, o cancelamento espelha as formas da venda e a devolução usa a forma única; com pagamento misto, é obrigatório informar.
  - O dinheiro sai do caixa da venda, se aberto; senão, do caixa aberto do ADMIN; sem caixa aberto, 422.
  - Reembolso em dinheiro não passa do que há na gaveta.
- **Fechamento do caixa**: esperado = vendas − reembolsos, por forma (`CaixaService.recebidoPorForma`). A venda cancelada continua somando, porque o dinheiro entrou, e o reembolso desconta. Estorno de PIX num caixa sem vendas de PIX deixa o esperado negativo, como no extrato da maquininha.
- **Comprovante**: HTML de 80 mm com itens, descontos, formas de pagamento, troco, total, "VENDA CANCELADA" quando for o caso e a frase "Este comprovante não possui valor fiscal". Tem escape de HTML (testado com `<b>` no nome do produto), CSP `default-src 'none'` e a mesma regra de acesso da consulta da venda.

**Cenários de aceite 1 a 7: todos passando** (`CenariosAceiteIntegrationTest`, pela API e com usuários reais). É o critério de pronto da etapa 4.

Testes: 202, sem falhas (eram 168).

### Decisões (aprovadas em 2026-12-01)
- **Reembolso registrado no caixa**, por forma de pagamento. A outra opção, só estoque, deixaria o fechamento com diferença a cada devolução em dinheiro.
- **Comprovante feito agora** (o roteiro o previa na etapa 6), porque o cenário 1 pede a impressão. A interface da etapa 5 só abre o HTML e chama `window.print()`.
- **Ordem das travas** na devolução: caixa do reembolso → venda → produtos (id). Nenhum outro fluxo trava uma venda existente, então não há ciclo.
- **Devolução que zera todos os itens** mantém a venda `CONCLUIDA` (com tudo devolvido); só o cancelamento muda o status.
- **Movimentação de entrada** grava o preço praticado do item (bruto), como na saída. O valor líquido devolvido fica nas tabelas de devolução.

### Pendências
- **Curva ABC**: soma as SAÍDAS brutas, então um item vendido e depois devolvido continua contando como consumo. Tratar na etapa 6 (abater as ENTRADAs de origem VENDA ou usar as tabelas de venda).
- Cliente na venda (opcional, escopo 4.2): a tabela `clientes` ainda não existe.
- `GET /api/vendas` com filtros e os relatórios de vendas, cancelamentos e devoluções: etapa 6.
- Nome da loja no comprovante: ainda não existe configuração; o cabeçalho é "COMPROVANTE DE VENDA".
- As migrações V5, V6 e V7 foram testadas só no H2. Antes do deploy, rodar contra um PostgreSQL descartável.
- ~~Etapa 3: o código de barras ainda falta e entra como **V8**~~ (feito na etapa 5, commit `aa9bedd`).

## Etapa 5: Interface (em andamento, branch `etapa5/interface`, criada a partir de `etapa4/caixa`)

### 5A. Arquitetura do frontend (concluído em 2026-12-01; plano aprovado)

| Commit | O que mudou |
|--------|-------------|
| `0911d1f` | `GET /api/me` (login, nome, perfil) para qualquer perfil logado. `MeIntegrationTest`: cada perfil recebe o próprio; com `X-Requested-With`, o 401 vem sem `WWW-Authenticate`. |
| `99e947c` | `frontend/`: Vite + React + TypeScript strict. Cliente HTTP, login, sessão, menu por perfil e páginas vazias. |

Testes: backend 206, sem falhas (eram 202). Frontend 53 (vitest), sem falhas.
Conferido pelo proxy do Vite, com o backend em dev: login válido, senha errada (401 sem desafio), 429 após 5 erros e F5 numa rota do React.

### Decisões (aprovadas em 2026-12-01)
- **Autenticação: HTTP Basic, como a API já faz.** Sem token nem sessão no servidor. O token exigiria tabela ou dependência nova, expiração, revogação e reabrir CSRF, o que não compensa com poucos terminais. Se a meta de "item em menos de 1 s" apertar por causa do BCrypt em toda requisição, a troca fica só em `frontend/src/api/cliente.ts`.
  - Credenciais em memória e em `sessionStorage` (sobrevive ao F5, some ao fechar a aba; nunca `localStorage`).
  - `X-Requested-With: XMLHttpRequest` em toda chamada: sem a janela de login nativa.
  - 401 numa chamada da sessão volta ao login. Logout automático após 30 min sem teclado ou mouse (`auth/inatividade.ts`), porque o terminal é compartilhado.
  - O risco do Basic no navegador é XSS (o script lê a senha): nada de `dangerouslySetInnerHTML` e CSP rígida no Caddy.
- **Caddy serve os estáticos e faz proxy só da API.** O Spring não serve o frontend. Configuração decidida, para implementar na **etapa 7**:
  - `handle` para `/api/*`, `/actuator/health`, `/swagger-ui*` e `/v3/api-docs*` → `reverse_proxy app:8080`.
  - Demais caminhos: `root /srv`, `try_files {path} /index.html`, `file_server`. `/assets/*` com cache `immutable`; `index.html` com `no-cache`.
  - CSP só no bloco do frontend (`default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'`...). O comprovante mantém a CSP própria.
  - Imagem `Dockerfile.proxy` multi-stage: `node` faz `npm ci && npm run build`, `caddy:2-alpine` copia `dist/` para `/srv`. O serviço `proxy` do compose passa a usar `build:`.
- **Em dev**, o Vite (5173) repassa `/api` ao Spring (8080): mesma origem, sem CORS.
- **Dependências**: `react`, `react-dom`, `react-router` (produção); `vite`, `@vitejs/plugin-react`, `typescript`, `@types/react*`, `vitest` (desenvolvimento). Versões exatas no `package.json`, com o `package-lock.json` no Git. Ficaram de fora: axios, gerenciador de estado, React Query, biblioteca de componentes ou CSS, de formulário, de datas e de dinheiro, gerador de tipos e ESLint.
  - `react-router` na **7.18**, não na 8: a 8 exige Node ≥ 22.22, e a máquina de dev tem 22.13. Subir de versão quando o Node for atualizado.
- **Dinheiro e quantidade no navegador** em inteiros (centavos e milésimos; `util/dinheiro.ts` e `util/quantidade.ts`), só para a prévia. Quem decide o valor é a API. `subtotal` usa `BigInt` e arredonda meio para cima, como `Dinheiro.de`.
- **Menu por perfil** em `auth/permissoes.ts`, espelho do `SecurityConfig` só para conforto. O CAIXA vê Venda, Caixa e Vendas (as próprias). A consulta de produtos dele é pela tela de venda.
- **Comprovante e CSV** são buscados com `fetch` (precisam do Basic): o comprovante vai num `<iframe srcdoc sandbox>` com `print()`, e o CSV vira download por `Blob` (`api.texto` e `api.baixar`).

### 5B. Tela de venda (concluído em 2026-12-01; plano aprovado, com a V8 antes)

| Commit | O que mudou |
|--------|-------------|
| `aa9bedd` | **V8 (etapa 3)**: `produtos.codigo_barras`, opcional, único, de 8 a 14 dígitos (texto; zeros à esquerda contam), com UNIQUE e CHECK. `GET /api/produtos/codigo/{codigo}` (produto ativo, todos os perfis) e `?q=` casando o código exato. Repetido 409, formato inválido 400. Testes: `CodigoBarrasIntegrationTest`, `MigracaoV8Test`, `ProdutoTest`. |
| `5fceada` | 422 de estoque insuficiente com a lista `faltas` (`EstoqueInsuficienteException`), na venda e na OS. O `detail` não mudou. |
| `c8aba67` | Tela de venda (`frontend/src/paginas/venda/`). |

Testes: backend 216, sem falhas (eram 206). Frontend 90, sem falhas (eram 53).
Conferido pelo proxy do Vite, com o backend em dev:
- o leitor encontra produto com zeros à esquerda;
- o 422 traz `faltas`;
- a venda mista sai com troco;
- o reenvio com a mesma chave dá 200 `Idempotent-Replayed`;
- o comprovante abre;
- o CAIXA não recebe custo.

A tela em si (cliques e teclas no navegador) **não** foi testada por mim: está no roteiro manual abaixo.

Como a tela funciona:
- **Campo de código sempre focado.** Enter: só dígitos de 8 a 14 vão à rota do leitor; o resto, à busca. SKU exato ou resultado único entra direto; vários abrem a lista (↑/↓, Enter, Esc). `5*código` = 5 unidades. O mesmo produto soma na linha. As leituras entram em fila, para o leitor rápido não perder código.
- **Lista**: quantidade e desconto (R$ ou %) editáveis; preço editável só para o ADMIN (o campo fica amarelo quando difere da tabela).
- **Pagamento (F4)**: 1 Dinheiro, 2 PIX, 3 Débito, 4 Crédito; o valor vem com o que falta. Enter inclui; Enter (ou F4) finaliza; Backspace tira o último. Mostra pago, falta e troco, com as regras de `Venda.receber`.
- **Idempotência**: a chave é gerada na primeira tentativa e reusada enquanto o pedido for o mesmo (fica no rascunho, então vale até depois de um F5). O botão trava durante o envio.
- **Estoque insuficiente**: faixa vermelha com cada item (disponível × na venda), linhas em vermelho e "Ajustar ao disponível".
- **Venda concluída**: número, total e troco; Enter imprime o comprovante (iframe isolado + `print()`), Esc ou a próxima leitura começam outra venda.
- **Sem caixa aberto**, a própria tela pede o fundo de troco e abre o caixa.
- **Rascunho** da venda no `sessionStorage` da aba, por login; apagado ao concluir e ao sair.

### Decisões (2026-12-01)
- **Atalhos**: F2 buscar, F3 quantidade, F8 desconto da venda, F4 pagamento/finalizar, ↑/↓ item, Esc cancela o item selecionado (Ctrl+Z desfaz), Esc antes fecha o que estiver aberto ou limpa o campo. F1, F5, F6 e F7 ficam de fora (o navegador usa).
- **Código de barras sem conferir o dígito verificador**: etiquetas internas da loja podem não seguir o EAN. Ao atualizar o produto, `codigoBarras` omitido mantém o atual e `""` remove (como a `unidade`, para um cliente antigo não apagar o código).
- **CHECK com `REGEXP_LIKE`**: existe no H2 e no PostgreSQL 15+. O compose usa o 16; um PostgreSQL mais antigo não aplica a V8.
- **Chave de idempotência** com `crypto.getRandomValues` (32 hex), não `randomUUID`, que só existe em HTTPS ou localhost (um caixa acessando o dev pela rede local quebraria).

### Roteiro de teste manual
**Versão para apresentar: `docs/demo-pdv.html`** (abrir no navegador). Tem as etiquetas com código de barras para imprimir e 10 cenas com os valores esperados, conferidos contra a API. Os dados vêm de `bash scripts/dados-demo.sh`: 6 produtos, 5 com EAN-13 de uso interno (prefixo 2), e o operador `caixa1`. O roteiro curto abaixo continua valendo para testes rápidos.

Preparação (uma vez): `mvn spring-boot:run` e, em outro terminal, `cd frontend && npm run dev`. Abrir http://localhost:5173 e entrar como `admin` / `admin123`. Pelo Swagger (http://localhost:8080/swagger-ui.html, Authorize com admin):
- 3 produtos: um UN com `codigoBarras` (ex.: `7891234567895`), um UN sem código e um `M` (metro);
- ENTRADA de 10 em cada;
- um usuário CAIXA (`POST /api/usuarios`, ex.: `caixa1` / `Balcao2026x`).

1. **Abrir caixa**: entre como `caixa1`. A tela pede o fundo de troco; informe 100,00.
2. **Leitor**: com o cursor em qualquer lugar da tela, leia o código (ou digite `7891234567895` + Enter). O item entra com 1 UN; ler de novo soma 2 na mesma linha.
3. **SKU e nome**: digite o SKU exato + Enter (entra direto). Digite parte do nome comum a dois produtos + Enter: abre a lista; escolha com ↓ e Enter.
4. **Multiplicador**: `3*` + código. Num produto UN, `1,5*` + código mostra o aviso de quantidade inválida.
5. **Quantidade**: F3, digite `5`, Enter. O total da linha muda e o foco volta ao código.
6. **Cancelar item**: ↑/↓ para escolher, Esc remove (aviso "Ctrl+Z desfaz"), Ctrl+Z devolve.
7. **Desconto**: no desconto do item, `10%` + Enter; F8 e `2,00` + Enter no desconto da venda. Como CAIXA, um desconto acima de 10% da venda é recusado pela API ao finalizar, com a mensagem dela. Como `caixa1`, o preço não é editável.
8. **Pagamento misto com troco**: F4, `3` (Débito), ajuste para um valor menor que o total, Enter; `1` (Dinheiro), digite um valor acima do que falta, Enter. Confira falta 0 e o troco; Enter finaliza.
9. **Duplo Enter**: repita uma venda e tecle Enter várias vezes rápido no pagamento. Só um número de venda é gerado. Confira em `GET /api/caixas/atual` ou pelo saldo do produto.
10. **Comprovante**: no aviso "Venda nº N concluída", Enter abre a impressão (80 mm, com "não possui valor fiscal").
11. **Estoque insuficiente**: inclua `20*` + código de um produto com saldo menor e finalize. A faixa vermelha mostra disponível × na venda e a linha fica vermelha. Nada foi baixado (confira o saldo). "Ajustar ao disponível" corrige a quantidade.
12. **F5 no meio da venda**: os itens continuam. Sair (ou 30 min parado) apaga o rascunho.
13. **ADMIN**: entre como admin e abra o caixa dele. O preço é editável (campo amarelo quando difere) e o desconto acima de 10% passa.

### Correção: teclado travado depois de imprimir o comprovante (2026-12-02)
- **Sintoma** (cena 2 do roteiro): depois da impressão, a tela ficava em "Abrindo impressão…", o Esc não fechava o aviso e o F4 não abria o pagamento.
- **Causa**:
  - `imprimirHtml` dava foco à janela do iframe do comprovante, e daí em diante o teclado ia para o iframe, não para a tela.
  - A promessa só terminava com o `afterprint` (que nem todo navegador envia) ou depois de 60 s.
- **Correção**:
  - o foco não sai da tela, e se o navegador o deixar no iframe, ele é devolvido;
  - a impressão termina quando `print()` volta;
  - o iframe sai no `afterprint` ou em 60 s;
  - um comprovante que não carrega desiste em 10 s.
- Teste: `comprovante.test.ts` falhou antes da correção (4 de 6) e passa depois. Também conferido num Chrome 158 headless dirigido pelo protocolo de depuração, com Esc, clique em "Nova venda" e F4 depois da impressão.

### Correção: ordenação inválida dava 500 e o Swagger pedia `pageable` (2026-12-02)
- **Sintoma** (cena 8 do roteiro): o Swagger mostrava `pageable` como objeto obrigatório, com exemplo `size` 1 e `sort` "string". Executado assim, dava 500 em todas as listas paginadas (auditoria, caixas, produtos, OS, movimentações), porque o sort virava `ORDER BY` de um campo inexistente.
- **Correção**:
  - `@ParameterObject` nos `Pageable`: `page`, `size` e `sort` aparecem separados e opcionais;
  - `util/Paginacao`: as listas de ordem fixa (auditoria, caixas, movimentações) descartam o sort; produtos e OS aceitam uma lista fechada de campos e dão 400 (`erros.sort`) para o resto;
  - `precoCusto` fica fora da lista, porque ordenar por ele revelaria a ordem dos custos a VENDAS e CAIXA.
- Teste: `PaginacaoIntegrationTest` (8 testes). Antes da correção, 7 falhavam. Testes: backend 224, sem falhas.

### 5C. Telas de gestão (concluído em 2026-12-02; plano aprovado)

| Commit | O que mudou |
|--------|-------------|
| `9cf474d` | `GET /api/vendas` (histórico): filtros de período em dias inteiros (`de`/`ate`), `status`, `numero`, `caixaId` e `operador`; mais recentes primeiro, sort ignorado. O CAIXA recebe só as próprias vendas, qualquer que seja o operador pedido (como em `CaixaService.listar`). Linha = `VendaResumo`. Teste: `HistoricoVendasIntegrationTest`. |
| `38424a7` | Produtos: `?inativos=true` na lista e `POST /api/produtos/{id}/reativar` (ADMIN e ESTOQUE, pela regra de escrita de produtos). |
| `54f347e` | **V9** `clientes` + `/api/clientes` (CRUD, inativar = DELETE, reativar). Nome obrigatório; CPF/CNPJ, telefone e e-mail opcionais (LGPD). `model/Documento` confere os verificadores, inclusive do **CNPJ alfanumérico** (válido desde 07/2026), e guarda sem pontuação; repetido dá 409. Busca por parte do nome ou começo do documento. Testes: `DocumentoTest`, `ClienteIntegrationTest`. |
| `bf97165` | Frontend, base: API e tipos; `Pagina` no formato `page.totalElements`; permissões (tela de clientes e ações novas); `Dialogo`, `Paginacao`, `Campo`, `useConsulta`, `useEnvio`, `useAtraso`; `util/documento` (espelho do `Documento.java`). |
| `e44e0c7` | Telas de produtos, clientes, caixa e vendas. |

Permissões de clientes (aprovadas): buscar e cadastrar ADMIN, VENDAS e CAIXA; alterar ADMIN e VENDAS; inativar e reativar só ADMIN; ESTOQUE não acessa.

Como as telas funcionam (esconder botão é só conforto; a API barra por perfil):
- **Produtos**: busca com atraso de 300 ms, paginada. ADMIN e ESTOQUE têm cadastro e edição (com código de barras e unidade), entrada e saída manual, inativar (422 se houver estoque) e reativar ("Mostrar inativos"). VENDAS só consulta, sem a coluna de custo. Todos veem o histórico (kardex); valores só para quem vê custo.
- **Clientes**: o balcão busca e cadastra. VENDAS e ADMIN editam; só o ADMIN inativa e reativa. CPF/CNPJ conferido na tela antes de enviar.
- **Caixa**:
  - sem caixa aberto, reaproveita o `AbrirCaixa` da venda;
  - com caixa aberto: resumo (fundo, suprimentos, sangrias), Suprimento, Sangria e Fechar;
  - o fechamento é cego (só o contado, por forma); depois mostra esperado × contado com "sobra/falta/confere" e "Abrir novo caixa";
  - ADMIN e VENDAS veem também a lista de todos os caixas; o ADMIN pode operar e fechar o caixa de outro.
- **Vendas**:
  - começa nas vendas de hoje; filtra por período, número, situação e operador (este só para ADMIN e VENDAS);
  - "Ver as vendas deste caixa" chega com `?caixa=`;
  - o detalhe mostra itens, pagamentos e devoluções e reimprime o comprovante (`comprovante.ts` da venda);
  - Cancelar e Devolver só aparecem para o ADMIN, com motivo obrigatório;
  - na devolução de venda paga em mais de uma forma, aparecem os campos de reembolso por forma.

Testes: backend 260, sem falhas (eram 224). Frontend 128, sem falhas (eram 90).

Conferido num Chrome 158 headless, dirigido pelo protocolo de depuração, com o backend em dev e os dados de `scripts/dados-demo.sh`:
- o caixa1 abre o caixa pela tela e conclui 10 vendas só pelo teclado;
- suprimento; sangria acima do dinheiro recusada, depois aceita;
- o fechamento cego confere com a conta à mão (100 + 23,75 + 20 − 50 = 93,75 em dinheiro);
- o histórico mostra só as vendas do caixa1, sem Cancelar;
- como admin, devolução parcial, depois cancelamento; o estoque volta;
- o VENDAS não vê custo nem botões de edição; o ESTOQUE não tem Clientes.

Os valores do "Teste com operador" (abaixo) também foram conferidos na API.

Corrigido durante o teste: o Esc não fechava o diálogo quando o botão com foco sumia (depois de confirmar um cancelamento). Agora o Esc é ouvido na janela inteira, e só o diálogo de cima fecha.

**Critério de pronto ("um operador conclui 10 vendas de teste sem ajuda")**: depende de uma pessoa. O roteiro está em `docs/demo-pdv.html`, seção "Teste com operador": 10 vendas lidas como pedidos de cliente, com totais, trocos e o fechamento esperado. As cenas 9 e 10 do roteiro já usam as telas novas, sem Swagger.

### Decisões (2026-12-02)
- **Cliente na venda** (escopo 4.2) fica para depois: não entra no critério das 10 vendas e mexe na `VendaService`.
- **Produtos inativos** aparecem só com `inativos=true`. Ver um inativo não revela nada sensível, então a API não restringe o parâmetro por perfil; a tela mostra a opção só para ADMIN e ESTOQUE.
- **Histórico sem total do período**: os totais por período e forma são os relatórios de vendas da etapa 6.
- **Confirmar inativação** com `window.confirm`: simples e acessível pelo teclado.

### Pendências
- Rodar o "Teste com operador" com alguém que não acompanhou o desenvolvimento (critério de pronto da etapa 5).
- Cliente na venda (escopo 4.2): a API de clientes já existe; falta `cliente_id` na venda e o atalho na tela de venda.
- As mensagens de algumas regras do backend mostram número cru ("Sangria de 5000.00 maior que o dinheiro em caixa", "500,000 UN"). Formatar no padrão da tela.
- A V8 e a V9 foram testadas só no H2 (`MigracaoV8Test` aceita `-Dmigracao.url=jdbc:postgresql://...`). Rodar contra um PostgreSQL descartável antes do deploy, junto com V5–V7. Também conferir no PostgreSQL os filtros opcionais (`:param is null`) do histórico de vendas.
- Testar com o leitor e a impressora reais da loja (escopo, seção 10). Leitores costumam vir configurados para mandar Enter no fim; se o da loja mandar Tab, reconfigurar o leitor.

## Etapa 6: Relatórios e comprovante (concluída em 2026-12-02, branch `etapa5/interface`; plano aprovado)

Pedido: relatórios da seção 4.6 do escopo (API, tela e CSV) e comprovante não fiscal de 80 mm pela impressão do navegador, com "Sem valor fiscal". Pronto quando o fechamento de caixa confere com a contagem física no teste.

| Commit | O que mudou |
|--------|-------------|
| `4cf528b` | `service/Cupom`: monta cupons de 80 mm (texto escapado, 37 colunas). O comprovante de venda passa a usar o `Cupom`, com "SEM VALOR FISCAL" no topo e no rodapé. |
| `c05f94a` | `/api/relatorios/vendas/{periodo,formas,operadores,produtos,devolucoes,caixas}` com `de`, `ate` e `operador`, cada um também em `/csv` (util `Csv`). `util/Rateio` sai da `Venda` (maior resto) e serve ao rateio do desconto por produto. Testes: `RelatorioVendasIntegrationTest`, `VendasPorProdutoTest`. |
| `74ec19f` | `GET /api/caixas/{id}/comprovante`: cupom do fechamento (`ComprovanteFechamento`), só de caixa fechado (422 aberto; 404 caixa alheio para o CAIXA). Teste do critério: `FechamentoCaixaIntegrationTest`. |
| `79cf4b3` | Curva ABC: consumo = saídas − devoluções de venda (antes, uma venda devolvida contava como consumo). |
| `f4e11a5` | Tela Relatórios (abas por perfil, período com atalhos, CSV, Imprimir em cada fechamento) e "Imprimir fechamento" na tela Caixa. |

Regras:
- **Data do evento**: a venda conta na data da venda; o cancelamento e a devolução, no dia em que foram feitos (o mês fechado não muda depois). Por isso todos os relatórios fecham entre si: Σ por forma = Σ por dia = Σ por operador = Σ por produto = vendido − devolvido.
- Por forma, o dinheiro conta o recebido sem o troco; reembolsos saem da forma em que foram pagos.
- Por produto, o valor é o líquido do item com o desconto da venda rateado (a mesma conta da devolução).
- Fechamentos: só caixas fechados no período (data do fechamento). Esperado, contado e diferença por forma vêm da conferência gravada no fechamento.
- Período vazio = hoje; `de` depois de `ate` = 400.

**Critério de pronto**: `FechamentoCaixaIntegrationTest.fechamentoConfereComAContagemFisica`. Um turno com fundo de 150, cinco vendas, suprimento, sangria, uma devolução em dinheiro e um cancelamento no débito. A gaveta é contada cédula por cédula (100 + 20 + 10 + 2×2 + 1 = 135,00), o caixa fecha com diferença zero, e o relatório por forma bate com o esperado do caixa. Outro teste conta 5,00 a menos e o cupom mostra "falta R$ 5,00".

### Decisões (aprovadas em 2026-12-02)
- **CAIXA vê os relatórios de vendas**, só com os próprios dados: o serviço força o operador para o login dele, qualquer que seja o pedido. A tela esconde o campo de operador e as abas de estoque.
- **Abas de estoque na mesma tela**: baixo estoque (ADMIN, ESTOQUE, VENDAS), valor do estoque e Curva ABC (ADMIN, ESTOQUE).
- **Altura da página calculada**: o Chrome ignora `@page { size: 80mm auto }` (CSS inválido) e imprime em Carta. O cupom estima a altura pelas linhas e grava `size: 80mm Nmm`. Conferido imprimindo em PDF com o Chrome headless: 1 página de 80 mm com 1 item, com 25 itens e no fechamento.
- **Curva ABC** corrigida num commit separado.

Testes: backend 285, sem falhas, 1 ignorado (eram 260). Frontend 140, sem falhas (eram 128).

`docs/demo-pdv.html`: a cena 9 imprime o fechamento, a cena 11 passa pelos relatórios, e as cenas 1 e 6 citam o menu Relatórios do CAIXA. Os valores da cena 11 foram calculados à mão a partir das cenas anteriores; conferir na próxima demonstração.

### Pendências
- As consultas novas (`cast(... as LocalDate)`, `CASE` na Curva ABC) rodaram só no H2. Conferir num PostgreSQL descartável junto com as V5–V9.
- Imprimir o cupom na impressora térmica real da loja: a altura é estimada, e o driver pode ter margens próprias.
- A tela de relatórios não foi aberta num navegador nesta etapa (só `tsc`, testes e build). Passar por ela na próxima demonstração.

## Etapa 7: Implantação (concluída em 2026-12-02, branch `etapa7/implantacao`, criada a partir de `etapa5/interface`)

Pedido: frontend no Docker, servido pelo Caddy; validar com `docker compose up -d --build` e um `.env` de teste; README e Guia de Implantação; testar backup e restauração. Pronto quando o sistema completo sobe com um único comando e a restauração foi testada. Configuração do Caddy conforme decidido na 5A.

O que mudou:
- **`Dockerfile.proxy`**: `node:22-alpine` roda `npm ci` e `npm run build` (tsc + Vite); `caddy:2-alpine` recebe o `dist/` em `/srv` e o `Caddyfile`.
- **Compose**: o `proxy` passa a ser construído e só sobe depois da API saudável. O `Caddyfile` sai do bind mount e vai para a imagem; HTTP/3 (443/udp) liberado.
- **`Caddyfile`**:
  - `/api/*`, `/actuator/health`, `/swagger-ui*` e `/v3/api-docs*` vão para `app:8080`, sem mexer nos cabeçalhos da API (o comprovante mantém a CSP própria);
  - `/assets/*` com cache de 1 ano (`immutable`) só nos arquivos que existem; asset inexistente dá 404, nunca o `index.html`;
  - o resto usa `try_files {path} /index.html`, com `no-cache`, CSP, `nosniff` e `Referrer-Policy: no-referrer`.
- **`.dockerignore`**: tira do contexto do build o `.env` (e `.env.*`), `node_modules`, `dist`, documentos e `Comprovantes/`. O `.gitignore` passa a ignorar `.env.*` (menos o `.env.example`).
- **`scripts/backup.sh`**:
  - aceita `ENV_FILE` e `COMPOSE_PROJECT_NAME` (banco de teste);
  - grava num `.parcial` e só renomeia depois de `gzip -t`;
  - nome com segundos;
  - `--no-owner`.
- **`scripts/restaurar.sh`** (novo):
  - confere o arquivo e pede `RESTAURAR` (ou `CONFIRMAR=sim`);
  - faz backup de segurança e para a API;
  - `DROP DATABASE ... WITH (FORCE)`, `CREATE`, carga com `ON_ERROR_STOP`;
  - sobe a API com `--wait`.
- **Docs**: `docs/guia-implantacao.md` (novo), README e CLAUDE.md.

### Validação (Docker Desktop 29.9, projeto `estoque-teste`, `.env` de teste fora do repositório)
A stack antiga `estoque-os2` e o volume dela não foram tocados.
- **Um comando**: `docker compose up -d --build --wait` subiu db → app → proxy, todos `healthy`. O primeiro build levou 5,5 min.
- **Flyway V1–V9 no PostgreSQL 16.16**: todas aplicadas (antes só testadas no H2, pendência das etapas 4 a 6).
- **Proxy**:
  - `/`, `/venda` e `/relatorios` dão 200 com a CSP; asset com hash dá 200 `immutable`; asset inexistente dá 404 sem cache;
  - `/api/me` dá 401 sem desafio e 200 com Basic; `/actuator/health`, `/swagger-ui.html` (302) e `/v3/api-docs` respondem;
  - HTTP dá 308 para HTTPS;
  - `caddy validate` aceita a configuração; o log não tem erros.
- **API no PostgreSQL, pela HTTPS do Caddy**:
  - `scripts/dados-demo.sh` (com `API=https://localhost`) carregou os dados;
  - vendas com pagamento misto e troco; devolução parcial (o saldo 200 − 10 + 2 = 192 confere);
  - comprovante;
  - os relatórios de vendas (período, formas, operadores, produtos, devoluções, caixas), a Curva ABC, o valor do estoque, o baixo estoque e o CSV responderam 200. As consultas com `cast(... as LocalDate)` e `CASE` agora rodaram no PostgreSQL também.
- **Navegador**: Chrome headless dirigido pelo protocolo de depuração, com login pela tela, F5 em `/venda`, `/caixa`, `/vendas`, `/clientes`, `/produtos` e `/relatorios`. **Zero violações de CSP.** O comprovante no iframe `srcdoc` recebe o `<style>` e mostra "SEM VALOR FISCAL".
- `mvn test`: 285, sem falhas, 1 ignorado (o código Java não mudou).

### Teste de backup e restauração (banco de teste)
1. Dados criados pela API: 6 produtos, 2 vendas, 1 devolução e o caixa aberto. Retrato tirado com `pg_dump --data-only`.
2. `scripts/backup.sh`: 8 KB.
3. Mudanças depois do backup: 1 venda, 1 produto e 1 sangria.
4. **Recusas**: confirmação errada, arquivo inexistente e gzip corrompido. O script sai com 1 e o banco fica intacto (conferido pelo dump).
5. **Restauração** (`CONFIRMAR=sim scripts/restaurar.sh`): 1 min 33 s. O dump de dados ficou **idêntico, byte a byte**, ao retrato do passo 1.
6. **A aplicação voltou**:
   - login funcionando;
   - o produto novo sumiu e os saldos voltaram;
   - a venda seguinte recebeu o **nº 3** (a sequência veio no backup, sem lacuna);
   - o backup de segurança do passo 1 do script contém o estado com as mudanças.
7. Repetido com a versão final dos scripts: mesmo resultado (dump idêntico).

### Decisões
- **Caddyfile dentro da imagem** (era bind mount): a imagem do proxy é o que vai para produção, inteira. Mudar o Caddyfile exige `docker compose up -d --build proxy` (está no guia).
- **Sem HSTS por enquanto**: com `DOMAIN=localhost` ele ficaria gravado no navegador de quem testa. Acrescentar ao bloco do frontend quando o domínio real estiver no ar.
- **Restauração apaga e recria o banco**, em vez de restaurar por cima: um dump sobre tabelas existentes mistura dados. Por isso faz o backup de segurança antes e pede confirmação.
- **Node 22 no build**, igual à máquina de dev (o `react-router` está na 7 por causa do Node; ver 5A).

### Pendências
- Instalar no servidor da loja com o domínio real, conferir a emissão do certificado e agendar o backup no cron com cópia para fora do servidor (`docs/guia-implantacao.md`).
- HSTS no Caddy depois do domínio real.
- O teste da restauração usou um banco pequeno. Repetir com uma cópia do banco de produção, quando houver, para medir o tempo.

## Auditoria pré-homologação (2026-12-03, branch `auditoria/pre-homologacao`, criada a partir de `etapa7/implantacao`)
Auditoria delta, sem mudar código de produção: revalidação dos 35 itens antigos, varredura automática, `/code-review high` em venda e devolução, 3 lotes de revisão (caixa, segurança e front; clientes e comprovantes; relatórios e infraestrutura) e verificação dos achados médios e altos. Resultado completo na `AUDITORIA.md`.
- **Linha de base:** `mvn test` com 285 testes (0 falhas, 1 pulado); `npm test` com 140 testes; `npm run build` ok. Mesma contagem no fim.
- **Itens antigos:** 3 resolvidos (#1, #16, #20), 5 parciais e 27 abertos.
- **Itens novos:** #36–#62, sendo 9 médios e 18 baixos. Nenhum achado alto sobreviveu à verificação.
- **Confirmados por teste-probe vermelho:**
  - #38: trocar a unidade de um produto já vendido trava o cancelamento ou aceita devolução fracionada errada.
  - #39: um reembolso em PIX ou cartão fora do caixa da venda gera sobra falsa no fechamento.
- **Refutados por probe:** o bloqueio de login por IP atrás do Caddy funciona (o `X-Forwarded-For` é respeitado), e o comprovante de caixa aberto devolve 422 legível ao frontend.
- **Automático:** npm sem vulnerabilidades; nenhum segredo no histórico do git; dependências Maven paradas em julho de 2025 (#36).

## Lote 1 de correção da auditoria (2026-12-03, branch `correcao/lote1`, criada a partir de `auditoria/pre-homologacao`)
Os 12 bloqueadores da homologação foram resolvidos, um commit por grupo, cada um com teste antes da correção. A lista de commits está na `AUDITORIA.md` ("Lote 1 de correção"). Plano: `plans/done/2026-12-03-lote1-bloqueadores-homologacao.md`.
- **Configuração (#10, #37, #26):** o app não sobe sem `SPRING_PROFILES_ACTIVE`. `mvn spring-boot:run` e os testes usam `dev`. O Swagger fica desligado no `prod`.
- **Docker (#9, #27, #31, #32):**
  - fuso de Brasília no banco e no app;
  - o banco não publica porta;
  - `DOMAIN` é obrigatório;
  - o backup é gravado só para o dono.
- **Unidade (#38):** a unidade de um produto já vendido ou usado em OS não muda (422). Produto só com entradas continua podendo mudar.
- **Fechamento (#39, decisão B):** fora do DINHEIRO, o valor contado pode ser negativo (extrato com estorno). O DINHEIRO negativo continua recusado (agora 422, regra do domínio). A migração **V10** é em Java porque o nome do `CHECK` da V5 difere entre PostgreSQL e H2. Foi testada nos dois (PostgreSQL 16 num container descartável).
- **F5 (#42):** um erro do servidor depois do F5 mantém a sessão, o carrinho e a chave de idempotência; só o 401 tira da sessão. Entrar com outro login apaga o rascunho do anterior.
- **Restauração (#44):** restaura a partir de uma cópia privada do arquivo. Se falhar, informa o backup de segurança e o comando para voltar. Testada no Docker em três casos: normal, arquivo de 20 dias e dump quebrado.
- **Dados de demonstração (#45):** contra uma API que não seja local, `dados-demo.sh` exige `CONFIRMAR_PRODUCAO=sim` e `CAIXA_SENHA`. As senhas saem da linha de comando.
- **Revisão final** (`/code-review high` da branch): corrigidos em `b6efff5`:
  - perfil digitado errado (ex.: `producao`) também recusa subir;
  - o aviso de falha do `restaurar.sh` vale em todos os passos;
  - restaurar um backup antigo não o apaga;
  - login com ponto não herda o rascunho de outro operador;
  - `dados-demo.sh` não mostra a senha fora da máquina local.
- **Testes:**
  - `mvn test`: 294 testes (eram 285);
  - `npm test`: 154 (eram 140);
  - `npm run build`: ok;
  - novo `bash scripts/teste-scripts.sh` (10 cenários dos scripts, com docker e curl falsos).

### Pendências
- Lote 2: #36 (dependências), #41 (CPF/CNPJ para o balcão) e #43 (sessão sem prazo). Depois, o backlog por área.
- Validação no PostgreSQL (#6, #46): fora a V10, os relatórios e as travas continuam testados só no H2.
- Fora do Docker, o fuso continua o da máquina (#9 resolvido só no container).
- Corrida rara, registrada na revisão final: a troca de unidade pode passar se acontecer no mesmo instante em que se cria uma OS com o produto, porque a criação da OS não trava o produto. Efeito: o `finalizar` dá 422 e a quantidade é corrigida na OS.
- Javadoc fora do lugar em `VendaRepository`: o `existeItemComProduto` ficou entre o comentário e o método que ele descreve (no `OrdemServicoRepository` já corrigido na etapa 8A).

## Etapa 8A: Ordens de serviço, usuários e auditoria (concluída em 2026-12-04, branch `etapa8/os-usuarios-auditoria`, criada a partir de `main`; plano aprovado)
As três telas que estavam "em construção" agora funcionam de ponta a ponta, e os achados da auditoria nessas áreas foram fechados. Plano: `plans/done/2026-12-04-os-usuarios-auditoria.md`.
- **Commits:**
  - `b0146e4` OS: cliente do cadastro, travas, preço só do ADMIN, filtros e via impressa (migração **V11**: `cliente_id`, índices `idx_os_cliente` e `idx_os_abertura`, `valor_total` em NUMERIC(14,2));
  - `bfa4370` usuários: editar nome e perfil, trava do último ADMIN e trilha na auditoria;
  - `6aaf000` auditoria: filtros por ação, usuário, período e entidade;
  - `ef048ee` telas de ordens de serviço, usuários e auditoria (sai o `EmConstrucao.tsx`);
  - `50a2805` links de ação na tabela com o tamanho dos botões;
  - `6643f58` correções da revisão (`/code-review high` da branch).
- **OS:**
  - cliente opcional do cadastro, com o nome guardado como retrato; cliente inativo dá 422;
  - lista com busca por nº ou nome, situação, período e cliente; via impressa de 80 mm;
  - toda mudança trava a OS; em `finalizar`, OS → produtos (ordem de id) → detalhe;
  - preço diferente do cadastro só para ADMIN; item salvo sem preço mantém o gravado;
  - total e subtotal acima de NUMERIC(14,2) dão 422; `%`, `_` e `!` na busca são texto.
- **Usuários:** editar nome e perfil; o último ADMIN não sai (travas contra corrida); o ADMIN não se desativa nem se rebaixa; toda alteração trava a linha do usuário; criação, alteração, status e redefinição de senha ficam na auditoria (sem a senha).
- **Auditoria:** filtros por ação, usuário, período e registro; a tela de OS leva o ADMIN direto à trilha da OS.
- **Achados da auditoria resolvidos:** #2, #3, #5, #8, #13, #14, #15, #17, #24, #33 e #35 (situação em `AUDITORIA.md`).
- **Testes:**
  - `mvn test`: 326 testes, 0 falhas, 1 pulado (eram 294);
  - `npm test`: 195 (eram 154); `npm run build` ok;
  - testes concorrentes (finalização de duas OS, último ADMIN, senha × perfil) conferidos por mutação: sem a trava, falham.
- **Navegador** (Chrome headless, roteiro de 26 checagens): OS do cadastro com peças, transições, finalização com baixa de saldo, impressão, preço manual recusado para VENDAS, ESTOQUE só vê e finaliza, usuário criado, editado, desativado (401) e com senha redefinida, tudo conferido na auditoria com filtros. Sem erros no console.

### Decisões (2026-12-04)
- Do usuário: cliente da OS vinculado ao cadastro; preço manual na OS só para ADMIN; extras: editar usuário, auditar ações de usuário, imprimir a OS e filtros na auditoria.
- Minhas (corrigíveis): o ADMIN não se desativa nem se rebaixa; a resposta da OS traz só `clienteId` (o ESTOQUE lê OS, mas não vê dados de clientes).

### Pendências
- Validação das novas travas e da V11 no PostgreSQL (#6): testadas só no H2.
- Criar OS continua sem travar o produto (corrida rara com a troca de unidade, já registrada no Lote 1).

## Etapa 8B: Finalização (em andamento desde 2026-12-04, branch `etapa8/finalizacao`, criada a partir de `etapa8/os-usuarios-auditoria`; plano aprovado)
Fechar tudo o que estava aberto na auditoria, pôr o cliente na venda e preparar a homologação. Plano: `plans/pending/2026-12-04-finalizacao.md`.
- **Fases 1 a 4 (código e infraestrutura):** todos os itens abertos da auditoria resolvidos, commit a commit (tabela com commit e prova em `AUDITORIA.md`, seção "Etapa 8B"):
  - `63c9598` Spring Boot 3.5.16; `ed71e09` CPF/CNPJ mascarado no balcão; `af3ce58` sessão do navegador com prazo; `65e78f5` escrita de outro site recusada (CSRF);
  - `83083de` cliente do cadastro na venda (escopo 4.2; migração **V12**), no histórico, no comprovante e no rascunho da tela;
  - `184c3a9` estoque (**V13**: usuário na movimentação); `d1e7cbd` relatórios (**V14**: índices); `ace221e` venda e caixa (**V15**: CHECKs do fechamento); `3db7e53` clientes; `db0f1a6` mensagens com números em pt-BR; `d940fa8` fuso da loja por padrão e trava do produto ao criar/alterar OS; `4287f72` matriz de permissões;
  - `90f238f` e `0aeed57` frontend e cupom; `abffd5f` infraestrutura (app sem superusuário, imagens fixas, containers endurecidos, HSTS, modo rede local com `tls internal`, scripts sem executar o `.env`).
- **Fase 5 (revisão):** `/code-review high` da branch inteira: 3 bugs novos confirmados com teste vermelho e corrigidos em `ee63269` (auditoria com valores de 120 caracteres, **V16**; data absurda nas listas → 400; curinga na busca por documento) — itens #63 a #65 da auditoria. Conferências por script: DTOs × `api/tipos.ts`, `SecurityConfig` × `auth/permissoes.ts`, arquivos e símbolos citados nos documentos e no Javadoc — nada fora do lugar. README, CLAUDE.md e AUDITORIA.md atualizados; `APP_FUSO` repassado no `docker-compose.yml` e no `.env.example`.
- **Testes:**
  - `mvn test`: 381 testes, 0 falhas, 1 pulado (eram 326 no fim da 8A);
  - `scripts/testes-postgres.sh` (PostgreSQL 16.16 descartável): 381/0/1 com a V16;
  - `npm test`: 219; `bash scripts/teste-scripts.sh`: 0 falhas.
- **Fase 6 (documentos):** `301e5e6` — `docs/manual-operador.md`, `docs/checklist-homologacao.md`, `docs/guia-implantacao.md` reescrito (dois usuários do banco, modo domínio × rede local, servidor Windows, terminais, impressora e leitor) e `docs/relatorio-implantacao.md` + `.pdf`. Achado: o cupom não traz nome nem CNPJ da loja; ficou como decisão a tomar com o cliente.
- **Fase 7 (verificação), parte 1 (2026-12-05):** `scripts/testes-postgres.sh` com a V16: 381 testes, 0 falhas, 1 pulado no PostgreSQL 16.16; `npm run build` ok. Docker, navegador e fechamento ficaram para a próxima sessão (pouca memória livre na máquina).
- **Fase 7, parte 2 (2026-12-07):** testes no Docker, projeto `estoque-teste`, com um `.env` só de teste e banco novo até a V16.
  - Banco e API:
    - o usuário da aplicação não é superusuário, e o banco recusa a ele `CREATE` e `DROP`;
    - o aviso do `ADMIN_PASSWORD` aparece depois de reiniciar;
    - o backup levou 1,3 s;
    - a restauração de 6 passos levou 20 s e refez as permissões do usuário da aplicação. O resultado está no guia.
  - No navegador (Chrome headless roteirizado contra o Caddy, em HTTPS):
    - o caixa1 (perfil CAIXA) abriu o caixa e passou itens no leitor (`3*` e código), escolheu o cliente pelo F9 e pagou em PIX + dinheiro, com troco;
    - um Enter duplo gerou uma venda só;
    - o caixa foi fechado com a conferência e o operador saiu;
    - o admin abriu as telas de venda, caixas, vendas, clientes, produtos, OS, relatórios, usuários e auditoria, e abriu uma OS com cliente.
  - No console, nenhum erro nem violação de CSP. Só apareceram os 404 de `/api/caixas/atual`, a resposta normal quando não há caixa aberto.
  - No fim, o ambiente de teste foi apagado com `down -v`.
  - Nesta sessão só mudaram documentos, sem código novo, então não houve nova revisão.

### Decisões (2026-12-04 e 2026-12-05)
- Do usuário: corrigir tudo o que estava aberto; cliente na venda; servidor da loja ainda indefinido (o relatório cobre Linux com domínio e Windows em rede local); relatório de implantação em Markdown + PDF.
- Minhas (corrigíveis), com o motivo na `AUDITORIA.md`: CSRF pelos cabeçalhos do navegador em vez de exigir `X-Requested-With` (#11); `ADMIN_PASSWORD` com aviso no log em vez de Docker secret (#30); valor do estoque sem paginação (#23); soma das conferências do caixa conferida no domínio (#60); fechamento cego como dissuasão (#62); sem `pg_trgm` (#22).

### Pendências
- Merge na `main` e push: só com confirmação.
- Modo servidor Windows do guia escrito sem teste num servidor de loja.

### Importação de produtos por planilha (2026-12-07)
- Pedido: carga de produtos (código de barras, preço, estoque inicial) por planilha, pendente da implantação.
- Decisão do usuário: só cria produtos novos; SKU já cadastrado é erro da linha.
- Backend: `POST /api/produtos/importacao?simular=true|false` (ADMIN, ESTOQUE), `util/CsvLeitor`, `service/PlanilhaProdutos`, `ImportacaoProdutoService`, `dto/ImportacaoProdutosResponse`. Sem migração e sem dependência nova.
- Frontend: botão **Importar planilha** em Produtos (`ImportacaoDialogo`, lógica em `importacao.ts`): baixar modelo, conferir, importar.
- Testes: `mvn test` 402, 0 falhas, 1 pulado (eram 381); `npm test` 226 (eram 219); `npm run build` ok. Não rodado no PostgreSQL (`scripts/testes-postgres.sh`) nem no Docker.
- Manual do operador: seção 9.

### Fechamento da importação, unidades CX e PCT e desempenho (2026-12-07, branch `finalizacao/importacao-e-unidades`)
- Pacote da importação aplicado, e três correções que só apareceram aqui:
  - `1.000` numa planilha era lido como 1; agora é mil (mesma regra da tela);
  - 5.000 produtos levavam 57 s e a tela desistia aos 30 s com tudo já gravado: o envio de arquivo espera 5 min e a gravação esvazia o contexto do JPA a cada 100 linhas (30 s).
- **CX e PCT** (escopo 4.1): unidades inteiras, migração **V17**.
- **Meta do escopo "item em menos de 1 s"** (Docker local, 5.000 produtos, perfil CAIXA, pelo Caddy): leitor e busca por nome com mediana de 82 ms, pior caso 109 ms. Medir de novo na rede da loja.
- **Testes:** `mvn test` e `scripts/testes-postgres.sh` (PostgreSQL 16.16): 404, 0 falhas, 1 pulado; `npm test`: 228; `npm run build` ok.
- **Docker e navegador** (projeto `estoque-teste`, apagado no fim): importação pela tela, venda de 3 CX e estoque conferido. No console, só os 404 de `/api/caixas/atual`.
- Revisão desta branch: só a do próprio autor.

## Próximo passo
A etapa 8B e o fechamento da importação, CX e PCT já estão na `main`. Falta, com o cliente: decisões do relatório de implantação (seção 3), "Teste com operador" de `docs/demo-pdv.html`, impressora e leitor reais, instalação no servidor da loja e assinatura do checklist.
