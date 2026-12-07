# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# Projeto: Estoque, Ordens de Serviço e PDV

API REST em Spring Boot 3.5 · **Java 25** · Spring Data JPA · Flyway · Spring Security (HTTP Basic) · PostgreSQL (prod) / H2 (dev e testes). Código, nomes e mensagens em português.

## Comandos

- Testes (H2, sem Docker): `mvn test`. Se der "Unresolved compilation problems", o VS Code deixou classe quebrada em `target/`: `mvn clean test`
- A mesma suíte num PostgreSQL descartável (imagem do compose, apagado no fim): `bash scripts/testes-postgres.sh` (argumentos vão para o `mvn`)
- Um teste: `mvn test -Dtest=OrdemServicoIntegrationTest` ou `-Dtest=ProdutoTest#nomeDoMetodo`
- Rodar em dev (perfil `dev`, H2 em memória): `mvn spring-boot:run` — login `admin` / `admin123`
- Docker (perfil `prod`, PostgreSQL + API + Caddy HTTPS com a interface): `docker compose up -d --build` — exige `.env` (ver `.env.example`: `DB_USER`/`DB_PASSWORD` do dono do banco, usado pelo Flyway e pelo backup; `DB_APP_USER`/`DB_APP_PASSWORD` do app, só DML; `ADMIN_PASSWORD`, `DOMAIN`, `CADDY_TLS` (`internal` na rede local ou e-mail para Let's Encrypt), `HSTS_MAX_AGE`, `APP_FUSO` opcional). O app não publica porta; acesso só pelo Caddy. Passo a passo em `docs/guia-implantacao.md`.
- Swagger: `/swagger-ui.html` · Health: `/actuator/health` · Console H2 (dev, ADMIN): `/h2-console`
- Backup e restauração do banco: `scripts/backup.sh` e `scripts/restaurar.sh` (aceitam `ENV_FILE` e `COMPOSE_PROJECT_NAME` para um banco de teste)
- Testes dos scripts (docker e curl falsos, sem Docker): `bash scripts/teste-scripts.sh`
- Frontend (`frontend/`): `npm run dev` (5173, proxy `/api` → 8080), `npm test` (vitest), `npm run build` (`tsc` strict + Vite)

## Arquitetura

Camadas em `com.estoque`: `web` (controllers + `ApiExceptionHandler`) → `service` → `repository` → `model`; `dto` são records de entrada/saída.

- **Estoque**: o saldo (`Produto.quantidadeEstoque`) só muda por movimentação, via `EstoqueService.aplicar`, que grava `MovimentacaoEstoque` com preço, valor total e saldo após. A validação de saldo está no domínio (`Produto.baixar`). Defesas contra saldo negativo: `SELECT ... FOR UPDATE` (`ProdutoRepository`, `@Lock(PESSIMISTIC_WRITE)`), `@Version` e `CHECK (quantidade_estoque >= 0)` no banco.
- **Importação de produtos** (`POST /api/produtos/importacao?simular=`, corpo = CSV cru, até 2 MB): formato em `service/PlanilhaProdutos` (sem banco; cabeçalho por nome, sem acento), leitura em `util/CsvLeitor` (UTF-8 com/sem BOM ou Windows-1252, `;` ou `,`), regras e gravação em `ImportacaoProdutoService`. Só cria (SKU existente = erro da linha), tudo ou nada, erros por linha do arquivo (cabeçalho = 1) na resposta 200; estoque inicial por `EstoqueService.aplicar` (ENTRADA, MANUAL), travando em ordem de id depois de criar todos.
- **Ordens de serviço** (`OrdemServicoService`): estoque baixado só em `finalizar`, tudo ou nada numa transação; se faltar peça, 422 listando o que falta (por isso cancelar não estorna). Toda mudança começa travando a linha da OS (`findByIdForUpdate`); em `finalizar` a ordem é **OS → produtos (ordem de id) → leitura do detalhe** (nenhum outro fluxo trava OS: sem ciclo). Cliente opcional do cadastro (`clienteId`, o nome fica como retrato; inativo = 422). Preço de item diferente do cadastro e do já gravado: só ADMIN (422 para os demais) e auditado; item existente sem preço mantém o gravado. Total e subtotal limitados a `OrdemServico.VALOR_MAXIMO` (NUMERIC(14,2)). Via impressa em `service/ComprovanteOs`. Status: `ABERTA → EM_ANDAMENTO ⇄ AGUARDANDO_PECAS → FINALIZADA`; qualquer não encerrado → `CANCELADA`; OS encerrada é imutável.
- **Usuários** (`UsuarioService`): toda alteração trava a linha do usuário; desativar ou rebaixar ADMIN trava antes os ADMINs ativos (ordem de id) para garantir que sobra um. O ADMIN não se desativa nem se rebaixa. Criação, alteração, status e redefinição de senha vão para a auditoria (entidade `USUARIO`, nunca a senha).
- **Auditoria** (`AuditoriaService`): `GET /api/auditoria` com filtros opcionais `acao`, `usuario`, `de`/`ate` (dias inteiros; `de` > `ate` = 400), `entidade` e `entidadeId`. Buscas por texto com `LIKE` escapam `! % _` (`escape '!'`).
- **Caixa** (`CaixaService`, regras em `model/Caixa`): um aberto por operador (UNIQUE em `operador_aberto_id`, nulo depois de fechado); sangria, suprimento e fechamento travam a linha do caixa; fechamento confere esperado × contado por `FormaPagamento`. Vendas e reembolsos entram por `recebidoPorForma` (vendas − reembolsos, por forma). Posse do caixa é conferida no serviço (alheio = 404).
- **Venda** (`VendaService`, regras de valor em `model/Venda`): tudo ou nada; travas sempre na ordem caixa → produtos (id) → contador (`NumeracaoRepository`, sem lacunas). Idempotência por `Idempotency-Key` + hash do pedido. Baixa por `EstoqueService.aplicar` com origem `VENDA` e `venda_id`. Limite de desconto em `LimiteDesconto` (`app.pdv`).
- **Cancelamento e devolução** (`DevolucaoService`, regras em `Venda.cancelar/devolver`): só ADMIN; a venda nunca é apagada. Travas: caixa do reembolso → venda → produtos (id). Estorno por `EstoqueService.aplicar` (ENTRADA, origem `VENDA`). Valor líquido por item com rateio do desconto da venda (`Venda.liquidosPorItem`). Comprovante não fiscal em `service/Comprovante` (HTML com escape).
- **Segurança**: permissões por perfil (ADMIN, ESTOQUE, VENDAS, CAIXA) ficam todas em `config/SecurityConfig.java`, por rota/método — a primeira regra que casa vence, então as específicas vêm antes. Rota nova precisa entrar no `MatrizPermissoesIntegrationTest` (ele falha se algum mapeamento ficar de fora). CSRF: `OrigemCruzadaFilter` recusa escrita com `Sec-Fetch-Site` de outro site (ou `Origin` de outro host); força bruta: `BloqueioLoginFilter` (429). `AdminBootstrap` cria o `admin` na primeira execução (senha ≥ 8 caracteres de `ADMIN_PASSWORD`).
- **Clientes** (`ClienteService`): LGPD — para VENDAS e CAIXA o documento sai mascarado (`Documento.mascarar`), a busca exige termo e página limitada; só ADMIN busca por começo de documento. Alteração e status vão para a auditoria.
- **Datas**: filtros de lista com `de`/`ate` opcionais passam por `Periodos.doFiltro` (ano 2000–2999 e ordem, 400 no campo); relatórios limitam a 366 dias. O dia sai do fuso `app.fuso` (`APP_FUSO`, padrão `America/Sao_Paulo`, aplicado por `config/FusoHorario`).
- **Relatórios**: Curva ABC soma no banco e classifica em Java puro (`service/CurvaAbc`, testável sem banco). CSV via `util/Csv` (formato Excel pt-BR: `;`, vírgula decimal, UTF-8 com BOM, proteção contra injeção de fórmulas).
- **Frontend** (React + TS + Vite, poucas dependências): toda chamada passa por `src/api/cliente.ts` (HTTP Basic + `X-Requested-With`, erros RFC 7807 → `ErroApi`); tipos dos DTOs à mão em `api/tipos.ts`; menu por perfil em `auth/permissoes.ts` (espelho do `SecurityConfig`, só conforto); dinheiro em centavos e quantidade em milésimos (`util/`). Lógica em funções puras testadas com vitest. Em produção, `Dockerfile.proxy` compila o frontend dentro da imagem do Caddy, que serve `dist/` com a CSP e faz proxy de `/api` (regras no `Caddyfile`).
- **Testes**: unitários de domínio em `src/test/.../model` e `CurvaAbcTest`; integração herda `IntegrationTestBase` (`@SpringBootTest` + MockMvc, contexto único compartilhado, limpa as tabelas via JDBC em cada teste e tem helpers `produto/entrada/saida/saldo`). Novas tabelas precisam entrar na limpeza de `limparBanco()`.

## Regras do projeto

- Estoque só muda pelo `EstoqueService`, travando a linha do produto (vários produtos: travar em ordem de id).
- Schema só por Flyway (`ddl-auto: none`): nunca editar migração já aplicada; criar `src/main/resources/db/migration/V[n]__nome.sql`. SQL deve rodar em PostgreSQL e em H2 (`MODE=PostgreSQL`). Exceção: quando o SQL não pode ser o mesmo nos dois (ex.: restrição sem nome, cujo nome gerado difere), migração Java em `src/main/java/db/migration/V[n]__Nome.java` (ver V10), com teste próprio no padrão do `MigracaoV10Test`. A numeração é uma só para as duas pastas.
- A API devolve DTOs (records), nunca entidades. `open-in-view` desligado: carregar associações no serviço (ex.: `@EntityGraph`).
- Erros passam pelo `ApiExceptionHandler` em RFC 7807: 400 validação, 404 `NotFoundException`, 409 `ConflictException`, 422 `BusinessException`.
- Dinheiro é `BigDecimal` com 2 casas (`Dinheiro.de`).
- Quantidade é `BigDecimal` com 3 casas (`Quantidade.de`, recusa mais casas em vez de arredondar) e compara com `compareTo`. Validar contra a unidade do produto com `Produto.validarQuantidade` (`UN`, `CX`, `PCT` e `G` só inteiras). `preço × quantidade` passa por `Dinheiro.de`.
- Toda regra nova tem teste; `mvn test` deve passar antes de dar a tarefa como concluída.

## Fluxo

- Em mudanças grandes, mostre o plano e espere aprovação.
- Commits pequenos, com mensagem descritiva.
- Não adicionar dependências sem perguntar.

## Documentos

- Escopo do módulo PDV: `Escopo do Módulo PDV (Ponto de Venda).docx` (ler antes de mexer no PDV: vendas, caixa, perfil CAIXA, código de barras).
- Roteiro de etapas: `Roteiro de Desenvolvimento no Claude Code.docx`.
- Progresso entre sessões: `PROGRESSO.md` (criar/atualizar ao fim de cada etapa).
