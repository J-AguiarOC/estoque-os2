# Plano: finalização do projeto, revisão completa e relatório de implantação (etapa 8B)

## Contexto
Etapa 8A concluída (branch `etapa8/os-usuarios-auditoria`, 7 commits à frente da `main`, não enviada). Falta fechar o projeto para instalar na loja do cliente. Levantamento feito (2026-12-04):
- **AUDITORIA.md:** 36 itens abertos/parciais — antigos #4, #6, #7, #11, #12, #18, #19, #21, #22, #23, #25, #28, #29, #30, #34; novos #36, #40, #41, #43, #46–#62. Nenhum alto.
- **Escopo do PDV:** cliente na venda (4.2) não existe (só a OS tem `cliente_id`).
- **PROGRESSO (pendências):** criar/editar OS não trava o produto (corrida com a troca de unidade); mensagens da API com número cru ("5000.00", "500,000 UN"); fuso fora do Docker é o da máquina; Javadoc fora do lugar em `VendaRepository.java:55-57`.
- **Roteiro, etapa 8 (homologação):** `docs/manual-operador.md` e `docs/checklist-homologacao.md` (7 cenários de aceite com campo de resultado) — ainda não existem.
- **Desvios de documentação:** README desatualizado (CAIXA "não acessa relatórios", falta `PUT /api/usuarios/{id}`, ordem de travas da OS invertida, perfil "TECNICO" inexistente, tabela de rotas sem clientes/auditoria/relatórios de vendas/comprovantes, filtros da OS); guia de implantação cita Swagger (desligado no prod) e não fala de impressora, leitor, tela de usuários nem HSTS; resumo da `AUDITORIA.md:113` desatualizado.
- **Estrutura:** `.gitignore` sem `~$*` e `Comprovantes/`; histórico linear e mensagens de commit consistentes (nada a reescrever); sem CI nem linter (só `tsc` strict).

Decisões do usuário (2026-12-04): corrigir **tudo que está aberto**; do escopo, incluir **cliente na venda**; servidor da loja **ainda indefinido** (o relatório cobre Linux com domínio e Windows em rede local); relatório em **Markdown no repositório + PDF**.

Minhas decisões (corrigíveis):
- Nova branch `etapa8/finalizacao` a partir da atual; um commit por grupo de itens, cada regra com teste vermelho antes (TDD), como nas etapas anteriores.
- **Nada de dependência nova.** #36 é só subir a versão do Spring Boot dentro da linha 3.5 (último patch) — sem trocar de major. PostgreSQL nos testes (#6) por um perfil de teste apontando para um container descartável (o driver já existe), não Testcontainers. PDF gerado pelo Chrome headless (`--print-to-pdf`), já usado nas verificações.
- **Não reescrever histórico.** "Erros em commit" = o que a revisão achar vai em commits novos de correção; no fim, merge fast-forward na `main` e push **só depois de eu confirmar com você**.
- #11 (CSRF com HTTP Basic): exigir `X-Requested-With` em toda escrita em `/api` (filtro no `SecurityConfig`) — um formulário de outro site não consegue mandar esse cabeçalho. A senha no `sessionStorage` passa a expirar (#43).

Skills: `superpowers:test-driven-development`, `superpowers:executing-plans`, `superpowers:systematic-debugging` em falhas, `superpowers:verification-before-completion`, `/code-review high` por lote, `superpowers:finishing-a-development-branch` no fim.

---

## Fase 1 — Estrutura e lote 2 (base para o resto)
1. `.gitignore`: `~$*`, `Comprovantes/`. Mover planos concluídos para `plans/done/`.
2. **#36** Spring Boot para o último 3.5.x (`pom.xml:10`); `mvn test` verde antes de seguir.
3. **#41** CPF/CNPJ mascarado para CAIXA e VENDAS (ex.: `***.456.789-**`) na `ClienteResponse`; busca por prefixo de documento só para ADMIN; listar clientes exige termo de busca para esses perfis. Teste por perfil.
4. **#43** sessão do frontend com prazo (inatividade e máximo absoluto) em `auth/sessao.ts`; F5 não renova. Testes vitest.
5. **#11** filtro que recusa escrita sem `X-Requested-With` (403); teste de integração. `cliente.ts` já envia.

## Fase 2 — Cliente na venda (escopo 4.2)
- Migração **V12** `vendas.cliente_id` (FK + índice), SQL comum a PostgreSQL e H2.
- `VendaRequest.clienteId` opcional, inativo → 422 (mesma regra da OS, reaproveitar `resolverCliente`); `VendaResponse`/resumo com `clienteId` e nome; filtro `clienteId` no histórico (`GET /api/vendas`); nome no comprovante (`service/Comprovante`).
- Idempotência: `clienteId` entra no hash do pedido.
- Tela de venda: atalho para escolher/cadastrar cliente (reaproveitar a busca do `FormOrdemDialogo` e o `FormClienteDialogo`), mantido no rascunho do F5.
- Testes: integração (com/sem cliente, inativo, hash), vitest do rascunho.

## Fase 3 — Backlog do backend (por área, teste antes da correção)
- **Estoque/produtos/relatórios:** #4 (teste de concorrência que prova a trava: contagem exata, exceção específica); #18 (`EstoqueService.aplicar` recusa produto não travado — confere o `LockModeType` no `EntityManager`); #21 (usuário na movimentação, migração); #22 (LIKE com escape na busca de produto, igual à OS); #23 (baixo estoque e valor do estoque somados/paginados no banco); #25 e #48 (janela máxima de período nos relatórios e datas absurdas → 400, não 500); #34 (`Clock` fixo no teste).
- **OS:** travar os produtos (ordem de id) também em abrir/atualizar — fecha a corrida com a troca de unidade.
- **Venda/caixa:** #40 (total acima de NUMERIC(14,2) → 422); #47 (relatório por operador credita o reembolso como o fechamento); #50 (ticket médio e contagem sem vendas canceladas); #51 (`contagens: [null]` → 400); #60 (CHECKs de coerência do caixa, migração — Java se o nome da restrição divergir, padrão V10); #62 (CAIXA não recebe o esperado do caixa aberto pela API antes de fechar); #49 (índices em `devolucoes.data_hora` e `caixas.data_fechamento`).
- **Clientes:** #57 (corrida de documento duplicado com mensagem clara, reativar cliente inativo em vez de bloquear, auditar alterações); #58 (`Documento` valida antes de maiúsculas, recusa `ı`/`ſ`).
- **Transversal:** #19 (mensagem por restrição violada no `ApiExceptionHandler`); mensagens com número formatado em pt-BR (`Dinheiro`/`Quantidade` → texto "R$ 5.000,00", "500 UN"); fuso padrão `America/Sao_Paulo` no app (configurável), não o da máquina; Javadoc do `VendaRepository`.
- **Testes faltantes:** #7 (matriz perfil × rota × método, parametrizada a partir das regras do `SecurityConfig`); #61 (sangria concorrente, injeção de fórmula no CSV, escape do comprovante de fechamento); #46 (relatório de vendas confere com o fechamento do caixa).

## Fase 4 — Frontend e infraestrutura
- **Frontend:** #52 (`lerDinheiro("0.500")` → 0,50); #53 (`fetch` com prazo e resposta não-JSON tratada); conferir que ESTOQUE nunca abre o formulário de OS (chama `/api/clientes`, que ele não acessa).
- **Docker/Caddy/scripts:** #12 (app com usuário próprio do banco, não superusuário — script de init do Postgres + documentação de migração para instalações existentes); #28 (imagens com versão fixa); #29 (`mem_limit`, `read_only` onde der, `no-new-privileges`, `cap_drop`); #30 (`ADMIN_PASSWORD` por Docker secret/arquivo, sem ficar no ambiente); #54 (HSTS, `nosniff` em `/assets`, `/api` e `/actuator/info` sem cair no `index.html`); #55 (`.dockerignore` com `**/.env*`); #56 (`backup.sh`/`restaurar.sh` leem o `.env` sem executá-lo); #59 (CSP do comprovante com `sandbox` e `frame-ancestors`).
- **Modo rede local (servidor Windows):** Caddyfile aceitando `tls internal` por variável (`.env`), para IP/nome local sem domínio público; testado com Docker Desktop.
- **#6 PostgreSQL:** perfil de teste `pg` + `scripts/testes-postgres.sh` que sobe um PostgreSQL 16 descartável e roda `mvn test` contra ele; toda a suíte verde nos dois bancos.
- Testes: `bash scripts/teste-scripts.sh` ampliado para #56.

## Fase 5 — Revisão completa contra alucinação
Objetivo: nenhum trecho de código, comentário ou documento afirmando algo que o código não faz. Sete lotes (tamanhos equilibrados, ~2–5 mil linhas cada):
1. Estoque, produtos e relatórios de estoque; 2. OS e clientes; 3. Venda e devolução; 4. Caixa e relatórios de vendas; 5. Segurança, usuários, auditoria, camada web e `application.yml`; 6. Frontend: núcleo (`api/`, `auth/`, componentes, hooks, util) e PDV; 7. Frontend: demais telas + infraestrutura, scripts e documentos.

Para cada lote:
- `/code-review high` do lote + leitura própria com estas checagens:
  - todo símbolo, rota, coluna, propriedade e arquivo citado em código, Javadoc, comentário ou documento existe (grep/compilação);
  - DTO Java × `api/tipos.ts` campo a campo; `SecurityConfig` × `auth/permissoes.ts`; enums espelhados;
  - regra do `CLAUDE.md` respeitada (estoque só pelo `EstoqueService`, travas em ordem, DTO na API, RFC 7807, `Dinheiro.de`/`Quantidade.de`, Flyway);
  - código morto (classe, método, DTO, rota, CSS sem uso) — remover só com prova de que não é usado;
  - teste que passa sem testar nada (sem asserção, asserção fraca).
- Cada achado é confirmado antes de corrigir (leitura + teste-probe vermelho); refutados ficam registrados. Correções em commits pequenos com teste.
- Ao fim: `README.md` (rotas, perfis, travas, próximos passos), `CLAUDE.md`, `AUDITORIA.md` (todos os itens com situação e commit; resumo refeito), `PROGRESSO.md`.

## Fase 6 — Documentos de homologação e relatório de implantação
- `docs/manual-operador.md` (português simples, passo a passo: entrar, abrir caixa, vender com leitor, desconto, cliente na venda, cancelar/devolver (ADMIN), sangria/suprimento, fechar caixa, OS do início ao fim, o que fazer em erro comum).
- `docs/checklist-homologacao.md` (7 cenários de aceite do escopo + OS, usuários, impressora e leitor reais, backup/restauração; campo de resultado, observação e assinatura).
- `docs/guia-implantacao.md` atualizado (sem Swagger no prod, tela de usuários, HSTS, impressora 80 mm e leitor, modo rede local Windows).
- **`docs/relatorio-implantacao.md`** + **PDF** (Chrome headless): o que o sistema faz e não faz (sem NFC-e/TEF — fora do escopo); requisitos de servidor e terminais (Linux com domínio × Windows em rede local, com quadro para escolher); passo a passo da instalação e do primeiro acesso; usuários e perfis a criar; dados a coletar com o cliente antes (nome/CNPJ da loja, limites de desconto por perfil — hoje 10% "a definir", formas de pagamento, impressora e leitor, nº de terminais, contingência sem internet, rotina de nota fiscal); backup diário com cópia fora do servidor e teste de restauração; treinamento e acompanhamento da entrada em produção; riscos conhecidos e o que ficou fora; contatos e plano de volta (restaurar backup).

## Fase 7 — Verificação e fechamento
1. `mvn test` (H2) e `scripts/testes-postgres.sh` (PostgreSQL), `npm test`, `npm run build`, `bash scripts/teste-scripts.sh` — tudo verde, contagens registradas.
2. `docker compose up -d --build` em projeto de teste (`COMPOSE_PROJECT_NAME`), modo domínio local e modo `tls internal`; backup e restauração; app sobe com o usuário não-superusuário.
3. Navegador (Chrome headless, roteiro das etapas anteriores ampliado): venda com cliente, OS, caixa até o fechamento, usuários, auditoria, relatórios; sem erro no console nem violação de CSP. Os servidores que já rodam nas portas 8080 e 5173 continuam intocados.
4. `/code-review high` da branch inteira; corrigir o que sobreviver.
5. Merge fast-forward na `main` e push para o GitHub — **pergunto antes**.

## O que fica para você (não dá para fazer daqui)
Teste com operador (10 vendas sem ajuda), impressora térmica e leitor reais, instalação no servidor da loja e assinatura do checklist — o relatório e o checklist guiam cada passo.

## Arquivos principais
`pom.xml`, `config/SecurityConfig.java`, `web/ApiExceptionHandler.java`, `service/{EstoqueService,VendaService,CaixaService,ClienteService,RelatorioService,RelatorioVendasService,OrdemServicoService,Comprovante}.java`, `model/{Venda,Caixa,Documento}.java`, `dto/{VendaRequest,VendaResponse,ClienteResponse}.java`, migrações V12+; `frontend/src/{auth/sessao.ts,api/cliente.ts,util/dinheiro.ts,paginas/venda/*}`; `docker-compose.yml`, `Dockerfile*`, `Caddyfile`, `.dockerignore`, `.gitignore`, `scripts/*.sh`; `README.md`, `CLAUDE.md`, `AUDITORIA.md`, `PROGRESSO.md`, `docs/*`.
