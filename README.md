# Estoque & Ordens de Serviço

Gestão de estoque, ordens de serviço e PDV: API REST e interface web. Spring Boot 3.5 · Java 25 · Spring Data JPA · Flyway · PostgreSQL (H2 em dev) · JUnit 5 · React + TypeScript + Vite · Caddy · Docker.

## Como rodar

**Sistema completo no Docker** (PostgreSQL + API + interface web com HTTPS; não precisa de Java, Maven nem Node na máquina). Copie `.env.example` para `.env`, preencha `DB_USER`, `DB_PASSWORD`, `ADMIN_PASSWORD` e `DOMAIN` e rode:
```bash
docker compose up -d --build
```
Abra `https://SEU-DOMINIO` (ou `https://localhost`, com aviso de certificado) e entre com `admin` e a senha do `ADMIN_PASSWORD`. O Caddy serve a interface e repassa `/api` ao Spring; a API não publica porta. Instalação no servidor, atualização, backup (`scripts/backup.sh`) e restauração (`scripts/restaurar.sh`): **[Guia de Implantação](docs/guia-implantacao.md)**.

**Local com H2 em memória** (Java 25 + Maven; ou abra no IntelliJ/VS Code)
```bash
mvn spring-boot:run
```
**Testes** (H2, não precisam de Docker): `mvn test`. A mesma suíte contra um PostgreSQL descartável, com a imagem da produção: `bash scripts/testes-postgres.sh` (precisa de Docker). Scripts de backup e restauração: `bash scripts/teste-scripts.sh` (sem Docker).

**Interface web em dev** (React + TypeScript + Vite, pasta `frontend/`; Node 22.12 ou mais novo). Com o backend rodando (`mvn spring-boot:run`), em outro terminal:
```bash
cd frontend
npm ci          # primeira vez
npm run dev     # http://localhost:5173 (o Vite repassa /api ao Spring na 8080)
```
Testes da interface: `npm test` · checagem de tipos e build de produção: `npm run build` (gera `frontend/dist`).

**Dados de demonstração** (só dev/homologação): com o backend no ar, `bash scripts/dados-demo.sh` cria 6 produtos (5 com código de barras) e o operador `caixa1`. O roteiro de demonstração, com as etiquetas para o leitor, está em `docs/demo-pdv.html`.

| O quê | URL (dev; no Docker, `https://SEU-DOMINIO/...`) |
|---|---|
| Interface web | http://localhost:5173 (dev) · `https://SEU-DOMINIO` (Docker) |
| Swagger UI (só dev; desligado no perfil `prod`) | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |
| Console H2 (só dev, ADMIN) | http://localhost:8080/h2-console — JDBC `jdbc:h2:mem:estoque`, user `sa`, senha vazia |

## Autenticação e perfis

Todas as chamadas exigem login (HTTP Basic). Na primeira execução é criado o usuário `admin`, com a senha de `ADMIN_PASSWORD` (em dev, `admin123`). `GET /api/me` devolve login, nome e perfil de quem está logado (qualquer perfil). Depois de 5 senhas erradas para o mesmo login e IP (ou 20 de um mesmo IP), as tentativas ficam bloqueadas por 15 minutos (429).

A interface web usa o mesmo HTTP Basic e manda `X-Requested-With: XMLHttpRequest`: com esse cabeçalho, o 401 vem sem `WWW-Authenticate` e o navegador não abre a janela de login dele. A sessão da interface termina depois de 30 minutos sem uso ou 12 horas depois do login, o que vier antes (recarregar a página não renova).

Proteção contra CSRF: toda escrita (fora GET, HEAD e OPTIONS) vinda de outro site é recusada com 403, pelos cabeçalhos que o navegador põe e uma página não forja (`Sec-Fetch-Site`; em navegador antigo, `Origin`). curl, scripts e a própria interface passam.

| Perfil | Permissões |
|---|---|
| ADMIN | Tudo: usuários, auditoria, cancelar e devolver venda, preço manual, desconto acima do limite, inativar cliente, ver o CPF/CNPJ inteiro |
| ESTOQUE | Produtos (cadastro, custo, movimentações), consultar e finalizar OS, relatórios de estoque (baixo estoque, valor, Curva ABC). Não vê clientes nem vendas |
| VENDAS | Consulta de produtos (sem custo); OS: abrir, editar, mudar status e finalizar; clientes: cadastrar, alterar e buscar; PDV: vender, o próprio caixa e consulta de todos os caixas e vendas; relatórios de vendas de todos e baixo estoque |
| CAIXA | Operador do PDV: consulta de produtos (sem custo), vender, o próprio caixa e as próprias vendas, cadastrar e buscar cliente; relatórios de vendas só com os próprios dados. Não acessa OS, cadastro de produtos, usuários, auditoria nem relatórios de estoque |

Clientes (LGPD): para VENDAS e CAIXA o CPF/CNPJ chega mascarado (`***982247**`), a busca exige ao menos 3 caracteres e acha pelo nome ou pelo documento inteiro, no máximo 50 por página; só o ADMIN lista todos e busca pelo começo do documento.

Gerenciar usuários (somente ADMIN): `POST /api/usuarios`, `GET /api/usuarios`, `PUT /api/usuarios/{id}` (nome e perfil), `PATCH /api/usuarios/{id}/status`, `PUT /api/usuarios/{id}/senha`. O ADMIN não se desativa nem se rebaixa, e sempre sobra um ADMIN ativo.

Nos exemplos com `curl`, use `-u USUARIO` (o curl pede a senha). Em produção, a URL é `https://SEU-DOMINIO`.

## Endpoints

| Método | Rota | Descrição |
|---|---|---|
| POST/GET | `/api/produtos` | criar / listar (paginado, `?q=` filtra por parte do nome, parte do SKU ou código de barras exato) |
| GET | `/api/produtos/codigo/{codigoBarras}` | produto ativo pelo código de barras (leitor da tela de venda; todos os perfis) |
| GET/PUT/DELETE | `/api/produtos/{id}` | detalhe / atualizar / inativar (exclusão lógica) |
| POST | `/api/produtos/{id}/reativar` | reativa um produto inativo |
| POST/GET | `/api/produtos/{id}/movimentacoes` | registrar ENTRADA/SAIDA / histórico (kardex, com o login de quem fez) |
| POST/GET | `/api/ordens-servico` | criar / listar (`?status=&q=&de=&ate=&clienteId=`; `q` acha pelo número ou por parte do nome do cliente) |
| GET/PUT | `/api/ordens-servico/{id}` | detalhe com itens / atualizar (só OS não encerrada) |
| GET | `/api/ordens-servico/{id}/comprovante` | via impressa da OS em HTML |
| PATCH | `/api/ordens-servico/{id}/iniciar` · `aguardar-pecas` · `finalizar` · `cancelar` | transições de status |
| POST/GET | `/api/clientes` | cadastrar / buscar (`?q=&inativos=`) |
| GET/PUT/DELETE | `/api/clientes/{id}` | detalhe / alterar / inativar (só ADMIN) |
| POST | `/api/clientes/{id}/reativar` | reativa (só ADMIN) |
| GET | `/api/relatorios/baixo-estoque` | produtos com saldo <= mínimo |
| GET | `/api/relatorios/estoque/valor` (+ `/csv`) | valor do estoque a custo e a venda |
| GET | `/api/relatorios/curva-abc?inicio=&fim=` (+ `/csv`) | Curva ABC das saídas (padrão: últimos 30 dias) |
| GET | `/api/relatorios/vendas/periodo` · `formas` · `operadores` · `produtos` · `devolucoes` · `caixas` (+ `/csv` em cada um) | relatórios de vendas (`?de=&ate=&operador=`; sem datas, o dia de hoje; até 366 dias) |
| POST | `/api/caixas/abrir` | abre o caixa de quem está logado (`{"fundoTroco":100}`); 409 se já houver um aberto |
| POST | `/api/caixas/{id}/sangria` · `suprimento` | retirada / reforço (`{"valor":50,"motivo":"..."}`) |
| POST | `/api/caixas/{id}/fechar` | conferência por forma de pagamento (`{"contagens":[{"forma":"DINHEIRO","valorContado":350}]}`) |
| GET | `/api/caixas` (`?status=&operador=`) · `/api/caixas/{id}` · `/api/caixas/atual` | listar / detalhe / caixa aberto de quem está logado |
| GET | `/api/caixas/{id}/comprovante` | comprovante de fechamento em HTML |
| POST | `/api/vendas` (cabeçalho `Idempotency-Key` obrigatório) | finaliza a venda: itens, pagamentos e cliente (opcional) juntos, tudo ou nada. 201 nova; 200 + `Idempotent-Replayed: true` no reenvio |
| GET | `/api/vendas` (`?de=&ate=&status=&numero=&caixaId=&operador=&clienteId=`) | histórico, mais recentes primeiro (o CAIXA vê só as próprias) |
| GET | `/api/vendas/{id}` | venda gravada (itens, pagamentos, troco, devoluções) |
| GET | `/api/vendas/{id}/comprovante` | cupom não fiscal de 80 mm em HTML, para o navegador imprimir |
| POST | `/api/vendas/{id}/cancelar` | cancelamento total, só ADMIN (`{"motivo":"..."}`; `reembolsos` opcional) |
| POST | `/api/vendas/{id}/devolucoes` | devolução parcial, só ADMIN (`{"motivo":"...","itens":[{"produtoId":1,"quantidade":1}]}`) |
| GET | `/api/auditoria` (`?acao=&usuario=&de=&ate=&entidade=&entidadeId=`) | trilha de auditoria, mais recentes primeiro (só ADMIN) |
| GET | `/api/me` | quem está logado |
| POST/GET, PUT, PATCH | `/api/usuarios`, `/api/usuarios/{id}`, `.../status`, `.../senha` | usuários (só ADMIN; ver acima) |

Exemplo rápido:
```bash
curl -u admin -X POST localhost:8080/api/produtos -H 'Content-Type: application/json' \
  -d '{"sku":"PNE-175","nome":"Pneu 175/70","precoCusto":300,"precoVenda":450,"estoqueMinimo":2}'
curl -u admin -X POST localhost:8080/api/produtos/1/movimentacoes -H 'Content-Type: application/json' \
  -d '{"tipo":"ENTRADA","quantidade":10}'
# produto vendido por peso: unidade KG e quantidades com até 3 casas
curl -u admin -X POST localhost:8080/api/produtos -H 'Content-Type: application/json'   -d '{"sku":"FIO-25","nome":"Fio de cobre 2,5mm","precoCusto":40,"precoVenda":65,"unidade":"KG","estoqueMinimo":0.5}'
curl -u admin -X POST localhost:8080/api/produtos/2/movimentacoes -H 'Content-Type: application/json'   -d '{"tipo":"ENTRADA","quantidade":1.250}'
curl -u admin -X POST localhost:8080/api/ordens-servico -H 'Content-Type: application/json' \
  -d '{"cliente":"João","valorMaoDeObra":80,"itens":[{"produtoId":1,"quantidade":2}]}'
curl -u admin -X PATCH localhost:8080/api/ordens-servico/1/iniciar
curl -u admin -X PATCH localhost:8080/api/ordens-servico/1/finalizar -H 'Content-Type: application/json' -d '{"solucao":"Troca realizada"}'
# PDV: abrir o caixa e vender (pagamento misto; em dinheiro, informe o valor entregue e o troco é calculado)
curl -u admin -X POST localhost:8080/api/caixas/abrir -H 'Content-Type: application/json' -d '{"fundoTroco":100}'
curl -u admin -X POST localhost:8080/api/vendas -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"itens":[{"produtoId":1,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":200},{"forma":"DINHEIRO","valor":300}]}'
```

## Regras de negócio

- **Saída nunca maior que o saldo**: validada no domínio (`Produto.baixar`), sob `SELECT ... FOR UPDATE`, com `@Version` como segunda defesa e `CHECK (quantidade_estoque >= 0)` no banco como terceira.
- **O saldo só muda por movimentação** (não há campo de estoque no cadastro). Cada movimentação guarda preço, valor total e saldo após o movimento.
- **Estoque da OS é baixado só na finalização**, tudo ou nada, em uma transação. Se faltar peça, nada é baixado e a resposta (422) lista o que falta. Por isso cancelar não exige estorno.
- **Status da OS**: `ABERTA → EM_ANDAMENTO ⇄ AGUARDANDO_PECAS → FINALIZADA`; qualquer estado não encerrado pode ir para `CANCELADA`. OS encerrada não pode ser alterada.
- Preço omitido: movimentação usa custo (ENTRADA) ou venda (SAIDA); item novo de OS usa o preço de venda do produto e item que já estava na OS mantém o preço gravado. Preço de peça diferente do cadastro e do já gravado: só ADMIN (422 para os demais), e vai para a auditoria. Total da OS limitado a R$ 999.999.999.999,99 (o que a coluna guarda).
- **Cliente** (OS e venda): opcional, escolhido do cadastro (`clienteId`); o nome fica gravado como estava na hora. Cliente inativo não entra em OS nem venda nova (422). Na OS, sem `clienteId`, o nome digitado é obrigatório. Alteração, inativação e reativação de cliente vão para a auditoria (documento mascarado).
- **Quantidades decimais**: 3 casas (`NUMERIC(15,3)`). Unidade do produto: `UN` (padrão), `CX`, `PCT`, `KG`, `G`, `M`, `L`; `UN`, `CX`, `PCT` e `G` só aceitam inteiros (fração dá 422). Mais de 3 casas dá 400, nunca é arredondado. Valores (`preço × quantidade`) são arredondados a 2 casas. Ao atualizar o produto sem `unidade`, a atual é mantida; não é possível passar para uma unidade inteira com saldo fracionado.
- Produto só pode ser inativado com estoque zero; produto inativo não entra em OS nem movimentações.
- **Venda** (`POST /api/vendas`): exige o caixa aberto de quem vende. Trava o caixa e os produtos (ordem de id), confere o estoque de todos os itens (falta → 422 listando o que falta, nada baixado) e baixa com origem `VENDA` ligada à venda. Número sequencial sem lacunas (venda recusada não consome número). A soma dos pagamentos cobre o total; troco só sai do dinheiro (PIX e cartão não passam do total). Preço diferente do cadastro: só ADMIN. Desconto (por item e na venda, em reais) acima do limite do perfil (`app.pdv.limite-desconto-percentual`, padrão 10% do bruto): só ADMIN. Os dois casos vão para a auditoria. Preços, descontos, SKU e nome ficam gravados na venda.
- **Idempotência**: o cliente gera uma `Idempotency-Key` (8 a 64 caracteres) por venda e reenvia a mesma em caso de dúvida. Mesma chave e mesmo conteúdo devolvem a venda já gravada, sem nova baixa; mesma chave com outro conteúdo, ou de outro operador, dá 409.
- **Cancelamento e devolução** (só ADMIN, motivo obrigatório): a venda nunca é apagada. Os itens voltam ao estoque por ENTRADA com origem `VENDA` ligada à venda, e a ação vai para a auditoria (`CANCELAMENTO_VENDA`, `DEVOLUCAO_VENDA`). O cancelamento devolve tudo o que restava e deixa a venda `CANCELADA`; a devolução parcial não passa do que resta de cada item. O valor devolvido é o líquido do item: o desconto da venda é rateado entre os itens e a última unidade leva o que falta, então tudo fecha com o total pago.
- **Reembolso**: `reembolsos:[{forma, valor}]` precisa somar exatamente o valor devolvido, e nenhuma forma devolve mais do que foi paga nela. Se não for informado, o cancelamento devolve nas formas em que a venda foi paga; a devolução usa a forma única da venda (com pagamento misto, é obrigatório informar). O dinheiro sai do caixa da venda, se ainda estiver aberto; senão, do caixa aberto de quem estorna (sem caixa aberto: 422). Reembolso em dinheiro não passa do que há na gaveta.
- **Caixa**: um aberto por operador (também garantido no banco). Sangria e suprimento exigem motivo; a sangria não passa do dinheiro em caixa. O fechamento grava, para DINHEIRO, PIX, DEBITO e CREDITO, o esperado, o contado (forma não informada = 0) e a diferença (`contado - esperado`: positiva é sobra). Dinheiro esperado = fundo + suprimentos - sangrias + vendas em dinheiro (líquidas de troco) - reembolsos em dinheiro; nas outras formas, vendas na forma - reembolsos na forma. Venda cancelada continua somando (o dinheiro entrou) e o reembolso desconta. Caixa fechado não muda. O operador mexe só no próprio caixa; o ADMIN opera e fecha qualquer um; caixa alheio responde 404. Esperado e diferença só aparecem depois do fechamento (fechamento cego).

## Decisões técnicas

- **Concorrência**: as linhas são travadas sempre na mesma ordem, e vários produtos em ordem de id (sem deadlock). OS: a linha da OS → os produtos → a leitura do detalhe, para o saldo lido já ser o definitivo (criar e alterar a OS também travam os produtos, então trocar a unidade de um produto não cruza com uma OS ganhando o item). Venda: caixa → produtos → contador de número. Cancelamento e devolução: caixa do reembolso → venda → produtos. Usuários: a linha do usuário, e antes os ADMINs ativos quando um ADMIN pode deixar de ser. No PostgreSQL, espera por trava acaba em 5 s (`lock_timeout`).
- **Fuso**: as datas são gravadas sem fuso; o dia do caixa, das vendas e dos relatórios usa `America/Sao_Paulo` (troca-se por `APP_FUSO`), não o fuso da máquina.
- **Curva ABC**: soma feita no banco (`valor_total` gravado na movimentação, índice por tipo+data); classificação em Java puro (`CurvaAbc`), testável sem banco. Um item entra na classe pelo % acumulado *antes* dele, então o item que cruza 80% continua em A.
- **Schema só por Flyway** (`ddl-auto: none`), SQL portável entre PostgreSQL e H2.
- **API devolve DTOs** (nunca entidades), `open-in-view` desligado, listagem de OS sem tocar nos itens, detalhe em uma consulta (`@EntityGraph`).
- **Erros em RFC 7807** (`application/problem+json`): 400 validação (com `erros` por campo), 404, 409 (SKU ou código de barras duplicado/concorrência), 422 (regra de negócio). O 422 de estoque insuficiente (venda e OS) traz também `faltas: [{produtoId, sku, nome, unidade, disponivel, necessario}]`.
- **Paginação** (`page`, `size`, `sort`, todos opcionais): auditoria, caixas, vendas e movimentações têm ordem fixa (mais recentes primeiro) e ignoram o `sort`. Produtos ordenam por `nome`, `sku`, `precoVenda`, `quantidadeEstoque` e `estoqueMinimo`; ordens de serviço, por `dataAbertura`, `dataFechamento`, `cliente`, `status` e `valorTotal`; clientes, por `nome` e `dataCadastro`.
- **Filtros por data** (`de`, `ate`, dias inteiros): datas fora de 2000 a 2999 ou `de` depois de `ate` dão 400 no campo; relatórios aceitam no máximo 366 dias. Outro campo dá 400 com `erros.sort` (o custo fica de fora para não revelar a ordem dos custos a VENDAS e CAIXA).
- **Código de barras** (`codigoBarras`): opcional, único, de 8 a 14 dígitos, guardado como texto (zeros à esquerda contam). Ao atualizar o produto, omitido mantém o atual e `""` remove.
- CSV pronto para Excel pt-BR (`;`, vírgula decimal, UTF-8 com BOM) e protegido contra injeção de fórmulas.

## Fora do escopo e próximos passos

Fora do escopo desta versão: nota fiscal (NFC-e/SAT) e TEF (o cartão é registrado como forma de pagamento, a maquininha é separada); o cupom é não fiscal. Sugestões para depois: custo médio ponderado nas entradas, integração contínua (CI) rodando `mvn test`, `npm test` e `scripts/testes-postgres.sh` a cada envio, e a definição com o cliente dos limites de desconto por perfil (hoje 10%).
