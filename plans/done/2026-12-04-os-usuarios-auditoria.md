# Plano: Ordens de Serviço, Usuários e Auditoria (etapa 8A)

## Contexto
O backend dessas três áreas existe desde as etapas 1–2 (`/api/ordens-servico`, `/api/usuarios`, `/api/auditoria`), mas o frontend mostra "Tela em construção" (`paginas/EmConstrucao.tsx`, mapa `PAGINAS` em `App.tsx`). A auditoria pré-homologação também deixou achados abertos justamente nessas áreas: OS (#2 reprecificação silenciosa, #3 OS lida sem trava, #5 sem teste de concorrência, #13 preço livre, #14 limites, #15 lista sem validação, #24 índice, #33/#35 testes fracos) e usuários (#8 sem testes, #17 corrida do último ADMIN).

Objetivo: as três telas funcionando de ponta a ponta, com o backend ajustado e os achados acima fechados, `mvn test`, `npm test` e `npm run build` verdes.

Decisões do usuário (2026-12-04):
- Cliente da OS **vinculado ao cadastro** (opcional, com o nome guardado como retrato).
- Preço diferente do cadastro em item de OS: **só ADMIN** (como na venda).
- Extras: editar nome/perfil de usuário, auditar ações de usuário, imprimir a OS, filtros na auditoria.

Minhas decisões (corrigíveis):
- Branch `etapa8/os-usuarios-auditoria` a partir de `main`; um commit por fase.
- O ADMIN não pode desativar nem rebaixar a si mesmo (evita se trancar fora no meio da sessão); a trava do "último ADMIN" continua.
- A resposta da OS traz só `clienteId` (nada de telefone/documento): o ESTOQUE lê OS mas não vê clientes (LGPD).
- O plano é salvo também em `plans/pending/2026-12-04-os-usuarios-auditoria.md` ao começar.

Skills na execução: `superpowers:test-driven-development` (teste vermelho antes de cada regra), `superpowers:executing-plans`, `superpowers:verification-before-completion`, `/code-review high` no fim.

---

## Fase 1 — Backend da OS

**Migração `V11__os_cliente_indices.sql`** (SQL comum a PostgreSQL e H2, padrão da V4/V9):
- `ordens_servico.cliente_id BIGINT NULL REFERENCES clientes(id)` + índice;
- índice em `ordens_servico(data_abertura)` (#24);
- `ordens_servico.valor_total` para `NUMERIC(14,2)`, alinhado ao subtotal do item (#14);
- índice em `auditoria(data_hora)` (se a V3 não tiver) para os filtros da fase 3.

**Cliente** (`OrdemServicoRequest`, `OrdemServico`, `OrdemServicoService`):
- `clienteId` opcional; com ele, o serviço carrega o `Cliente` (inativo → 422; inexistente → 404) e grava `cliente` = nome do cadastro. Sem ele, continua o texto livre (`cliente` obrigatório nesse caso → 400).
- `OrdemServicoResponse`/`Resumo` ganham `clienteId`.

**Correções:**
- #2: em `atualizar`, item já existente sem `precoUnitario` mantém o preço gravado; o preço do cadastro vale só para item novo (`OrdemServico.atualizar` / `resolverItens`).
- #13: preço diferente do cadastro **e** do já gravado no item → só ADMIN (422 para os demais), reaproveitando a mesma checagem de perfil da `VendaService`. Continua auditado (`PRECO_MANUAL_ITEM_OS`).
- #3: nova consulta `OrdemServicoRepository.travar(id)` (`@Lock(PESSIMISTIC_WRITE)`, sem itens). Ordem em `finalizar`: **trava OS → ids dos produtos → trava produtos (ordem de id) → lê o detalhe**. `atualizar`, `cancelar`, `iniciar` e `aguardarPecas` também travam a OS primeiro. Nenhum outro fluxo trava OS, então não há ciclo. Atualizar a frase da OS no `CLAUDE.md`.
- #15: `@Size(max = 200) List<@NotNull @Valid ItemOrdemServicoRequest>`; #14: `@DecimalMax` na quantidade do item.

**Listagem:** `GET /api/ordens-servico?status=&q=&de=&ate=&clienteId=` — `q` casa o número exato da OS ou parte do nome do cliente; período em dias inteiros como em `HistoricoVendas` (`de` > `ate` → 400). Consulta com filtros opcionais em `OrdemServicoRepository`, mantendo `OrdemServicoResumo` (sem N+1) e a lista branca de ordenação.

**Impressão:** `GET /api/ordens-servico/{id}/comprovante` → `service/ComprovanteOs` usando `service/Cupom` (cliente, problema, solução, itens, mão de obra, total, situação, "SEM VALOR FISCAL", `assinatura("Cliente")`), devolvido por `Respostas.cupom` como o da venda. Acesso igual ao `GET` da OS.

**Testes** (`OrdemServicoIntegrationTest`, `OrdemServicoTest`): vínculo com cliente (ativo, inativo, inexistente); #2; #13 por perfil (VENDAS 422, ADMIN ok + auditoria); filtros da lista; comprovante com escape de HTML; #5 duas OS com produtos em ordem inversa finalizadas em paralelo (latch; sem deadlock, saldo ≥ 0 e conferido); #33 falha no 2º `aplicar` via `@MockitoSpyBean` desfaz o 1º; #35 OS FINALIZADA imutável e `status()` no POST do `ApiIntegrationTest`; #15 `itens: [null]` → 400.

## Fase 2 — Backend de usuários

- `PUT /api/usuarios/{id}` com `UsuarioAtualizacaoRequest(nome, perfil)` em `UsuarioService.atualizar`.
- #17: `UsuarioRepository.travarAdminsAtivos()` (`FOR UPDATE`) antes de contar, em `definirAtivo` e `atualizar` (rebaixar o último ADMIN → 422).
- O próprio ADMIN não se desativa nem se rebaixa (422), via `UsuarioLogado.login()`.
- Auditoria (entidade `USUARIO`), novas constantes em `AcaoAuditada` (sem migração): `CRIACAO_USUARIO`, `ALTERACAO_USUARIO` (campo `nome`/`perfil`, antes → depois), `STATUS_USUARIO`, `REDEFINICAO_SENHA` (nunca grava a senha nem o hash).
- Testes (`UsuarioIntegrationTest`, completa o #8 e parte do #7): login duplicado 409 e normalizado, último ADMIN (desativar e rebaixar), auto-desativação, editar, cada ação gera auditoria, usuário desativado recebe 401 via `httpBasic`. Limpar `DELETE FROM usuarios WHERE login <> 'admin'` no teste.

## Fase 3 — Backend de auditoria

- `GET /api/auditoria?acao=&usuario=&de=&ate=&entidade=&entidadeId=` — filtros opcionais na `@Query` de `AuditoriaRepository.buscar` (mesmo padrão `:param is null`), período em dias inteiros, `de` > `ate` → 400. Ordem fixa continua.
- Testes em `AuditoriaIntegrationTest`: cada filtro, combinação, período inválido.

## Fase 4 — Frontend

Padrões a reaproveitar: `api/cliente.ts`, `useConsulta`, `useEnvio`, `useAtraso`, `Dialogo`, `Campo`, `Paginacao`, `MensagemErro`, `util/dinheiro.ts`, `util/quantidade.ts`, `util/formato.ts`, `componentes/comprovante.ts` (`imprimirHtml`), `paginas/clientes/FormClienteDialogo.tsx`, `paginas/venda/FaltaEstoque.tsx`, atalhos de período de `paginas/relatorios/relatorios.ts`. Lógica em funções puras com vitest.

- **Base:** `api/ordens.ts`, `api/usuarios.ts`, `api/auditoria.ts`; tipos em `api/tipos.ts` (`OrdemServico`, `StatusOrdemServico`, `Usuario`, `AcaoAuditada`, `RegistroAuditoria`…). Em `auth/permissoes.ts`: ações `editarOs` (ADMIN, VENDAS), `finalizarOs` (conforme `SecurityConfig` linha 82); preço na OS reaproveita `alterarPreco`.
- **`paginas/ordens/`**:
  - `TelaOrdens`: lista paginada com busca (nº ou cliente), situação e período; "Nova OS".
  - `FormOrdemDialogo`: cliente pela busca no cadastro (com "Cadastrar cliente" abrindo o `FormClienteDialogo`) ou nome livre; problema; mão de obra; itens com busca de produto, quantidade validada pela unidade e preço editável só para o ADMIN; prévia do total em centavos.
  - `DetalheOrdem`: itens e totais; botões só das transições válidas (Iniciar, Aguardar peças, Retomar, Finalizar com solução, Cancelar com confirmação), Editar enquanto aberta, Imprimir, e "Ver auditoria" (ADMIN) indo para `/auditoria?entidade=ORDEM_SERVICO&id=`. O 422 de falta de estoque mostra a lista `faltas`.
  - `ordem.ts` + `ordem.test.ts`: transições por status (espelho de `StatusOrdemServico.podeIrPara`), total da prévia, montagem do request (não manda `precoUnitario` quando igual ao gravado), filtro → query string.
- **`paginas/usuarios/`**: `TelaUsuarios` (login, nome, perfil, situação, criação; Novo, Editar, Ativar/Desativar com confirmação, Redefinir senha; botões de auto-desativação/rebaixamento escondidos para a própria linha). `formUsuario.ts` + testes: login no formato da API, checagem prévia de tamanho/classes da senha (a API decide; erros 400 de `erros.senha` exibidos no campo).
- **`paginas/auditoria/`**: `TelaAuditoria` com filtros (ação, usuário, período com atalhos, entidade + id lidos da URL), paginada; rótulos em português por ação e entidade em `auditoria.ts` + testes.
- `App.tsx`: registrar as três telas; apagar `EmConstrucao.tsx` (deixa de ser usado).

## Fase 5 — Verificação e fechamento

1. `mvn test` (baseline: 294, 0 falhas) e, no `frontend/`, `npm test` (baseline: 154) e `npm run build`. Toda falha investigada com `superpowers:systematic-debugging` até verde.
2. App em dev (`mvn spring-boot:run` + `npm run dev`) e navegador (Chrome headless, como nas etapas 5–7): como VENDAS, abrir OS com cliente do cadastro, adicionar peças, iniciar, aguardar peças, finalizar (saldo baixa) e imprimir; tentar preço manual (recusado); como ESTOQUE, só ver e finalizar; como ADMIN, criar usuário, editar perfil, desativar (login dele passa a dar 401), redefinir senha e conferir tudo na Auditoria com os filtros; zero violações de CSP.
3. `/code-review high` da branch; corrigir o que sobreviver.
4. Documentos: `PROGRESSO.md` (seção da etapa 8A), `AUDITORIA.md` (status de #2, #3, #5, #8, #13, #14, #15, #17, #24, #33, #35), `CLAUDE.md` (ordem de travas da OS, regra de preço na OS, filtros da auditoria) e `docs/demo-pdv.html` só se alguma cena mudar.

## Arquivos principais
- Backend: `service/OrdemServicoService.java`, `model/OrdemServico.java`, `repository/OrdemServicoRepository.java`, `web/OrdemServicoController.java`, `dto/OrdemServico*`, novo `service/ComprovanteOs.java`; `service/UsuarioService.java`, `web/UsuarioController.java`, `repository/UsuarioRepository.java`, novo `dto/UsuarioAtualizacaoRequest.java`; `model/AcaoAuditada.java`, `repository/AuditoriaRepository.java`, `service/AuditoriaService.java`, `web/AuditoriaController.java`; `db/migration/V11__os_cliente_indices.sql`.
- Frontend: `App.tsx`, `auth/permissoes.ts`, `api/tipos.ts`, novos `api/{ordens,usuarios,auditoria}.ts` e `paginas/{ordens,usuarios,auditoria}/`.
- Testes: `OrdemServicoIntegrationTest`, `OrdemServicoTest`, `UsuarioIntegrationTest`, `AuditoriaIntegrationTest`, `ApiIntegrationTest`, e os `*.test.ts` novos.
