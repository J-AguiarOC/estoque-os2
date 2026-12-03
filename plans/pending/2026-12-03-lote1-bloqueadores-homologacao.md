# Lote 1 de correção: bloqueadores da homologação. Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: use superpowers:executing-plans (recomendado aqui) ou superpowers:subagent-driven-development para executar tarefa por tarefa. Os passos usam checkbox (`- [ ]`).

**Objetivo:** corrigir os itens da `AUDITORIA.md` que bloqueiam a etapa 8: #10/#37, #26, #27, #31, #32, #9, #38, #39, #42, #44 e #45.

**Arquitetura:** correções pequenas e independentes, uma tarefa por área (config, infra, produto, devolução, sessão no front, scripts). Cada uma tem teste primeiro e commit próprio. Nenhuma dependência nova. Nenhuma migração nova, salvo se a decisão D1 mudar.

**Stack:** Spring Boot 3.5 / Java 25 / JUnit 5 + MockMvc (`IntegrationTestBase`); React + TS + vitest; Docker Compose + Caddy; bash.

**Spec:** `AUDITORIA.md`, seções "Bloqueia a homologação", "Itens novos" e "Testes-probe da Fase 5". Os cenários vermelhos estão em `plans/pending/probe-auditoria/ProbeAuditoriaTest.java.txt`.

## Restrições globais
- Regras do `CLAUDE.md`: estoque só via `EstoqueService`; erros RFC 7807 (400/404/409/422); schema só por Flyway (nunca editar migração aplicada); toda regra nova tem teste; `mvn test` verde antes de concluir; commits pequenos; sem dependência nova sem perguntar.
- Branch: `auditoria/pre-homologacao` (ou uma `correcao/lote1` criada a partir dela).
- Mensagens ao usuário em português, no tom das existentes.

## Decisão pendente (antes da Tarefa 4)
**D1 (#39): reembolso em forma não-dinheiro fora do caixa da venda.**
- **A (recomendada):** limitar o reembolso de cada forma ao que o caixa do reembolso recebeu nela (vendas − reembolsos), igual à regra que já existe para dinheiro (`DevolucaoService.java:128`). Como `CancelamentoVendaRequest` e `DevolucaoVendaRequest` aceitam `reembolsos`, o ADMIN escolhe reembolsar em DINHEIRO ou em outra forma disponível. Sem migração.
- **B:** permitir valor contado negativo nas formas não-dinheiro (o extrato da maquininha mostra -50). Exige migração para trocar o `CHECK (valor_contado >= 0)` da V5, cujo nome é gerado de forma diferente no H2 e no PostgreSQL: mais caro e mais arriscado.

## Foco da revisão
1. Um jar iniciado sem `SPRING_PROFILES_ACTIVE` deve **falhar** ao subir, com mensagem clara. Não pode subir com H2 (Tarefa 1).
2. Uma unidade trocada em produto só com entradas (nunca vendido nem usado em OS) continua permitida (Tarefa 3).
3. Uma devolução parcial que reembolsa várias formas de uma vez deve conferir o limite **por forma** (Tarefa 4).
4. Um F5 durante 502/503 mantém o carrinho **e** a `Idempotency-Key`. Entrar com **outro** login apaga o rascunho do anterior (Tarefa 5).
5. Uma restauração de um backup com mais de 14 dias deve funcionar (Tarefa 6).

---

### Tarefa 1: perfil obrigatório e Swagger fora da produção (#10, #37, #26)

**Arquivos:**
- Modificar: `src/main/resources/application.yml` (remover `spring.profiles.default: dev`; no documento `on-profile: prod`, adicionar `springdoc.api-docs.enabled: false` e `springdoc.swagger-ui.enabled: false`)
- Criar: `src/main/java/com/estoque/config/PerfilObrigatorio.java`
- Modificar: `src/main/java/com/estoque/EstoqueOsApplication.java` (chamar a checagem antes do `run`, ou registrar como `ApplicationListener<ApplicationEnvironmentPreparedEvent>`)
- Modificar: `src/test/java/com/estoque/service/IntegrationTestBase.java` (`@ActiveProfiles("dev")`), mais qualquer outra classe com `@SpringBootTest` que não herde dela (`grep -l @SpringBootTest src/test`)
- Modificar: `pom.xml`, no `spring-boot-maven-plugin`: `<configuration><profiles><profile>dev</profile></profiles></configuration>`, para que `mvn spring-boot:run` continue em dev
- Teste: `src/test/java/com/estoque/config/ConfiguracaoProducaoTest.java`

**Interfaces:**
- Produz: `PerfilObrigatorio.exigir(String[] perfisAtivos)`, que lança `IllegalStateException` com a mensagem "Defina SPRING_PROFILES_ACTIVE (dev ou prod)" quando o array está vazio.

- [ ] **Passo 1: escrever os testes que falham.** `ConfiguracaoProducaoTest`, unitário e sem Spring, lendo `application.yml` com `YamlPropertySourceLoader`:
  - `naoHaPerfilPadrao`: nenhum documento tem `spring.profiles.default`.
  - `swaggerDesligadoEmProducao`: o documento `prod` tem `springdoc.api-docs.enabled == false` e `springdoc.swagger-ui.enabled == false`.
  - `semPerfilAtivoFalha`: `assertThatThrownBy(() -> PerfilObrigatorio.exigir(new String[0])).hasMessageContaining("SPRING_PROFILES_ACTIVE")`; e `exigir(new String[]{"prod"})` não lança.
- [ ] **Passo 2:** `mvn test -Dtest=ConfiguracaoProducaoTest` → FALHA.
- [ ] **Passo 3:** implementar conforme a lista de arquivos.
- [ ] **Passo 4:** `mvn test` → tudo verde (as classes `@SpringBootTest` agora rodam em `dev`). Conferir à mão: `mvn -q package -DskipTests; java -jar target/estoque-os-*.jar` sem perfil → sai com a mensagem; `mvn spring-boot:run` → sobe em dev.
- [ ] **Passo 5:** commit "Exige perfil ativo e desliga o Swagger em produção (auditoria #10, #26)".

### Tarefa 2: Docker e backup (#27, #31, #32, #9)

**Arquivos:**
- Modificar: `docker-compose.yml`. Remover `ports` do `db` (#27). `DOMAIN: ${DOMAIN:?Defina DOMAIN no arquivo .env}` (#31). `TZ: America/Sao_Paulo` em `app` e `db` (#9).
- Modificar: `Dockerfile`: `ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Duser.timezone=America/Sao_Paulo"` (#9).
- Modificar: `scripts/backup.sh`: `umask 077` logo depois do `set -euo pipefail` (#32).
- Modificar: `docs/guia-implantacao.md`: trocar o acesso ao banco pela porta 5432 por `docker compose exec db psql`; dizer que `DOMAIN` é obrigatório.

- [ ] **Passo 1: verificação que falha antes.** `docker compose --env-file .env.example config | grep -E '5432:5432|localhost|TZ'` mostra a porta publicada e o `localhost`.
- [ ] **Passo 2:** aplicar as mudanças.
- [ ] **Passo 3: verificar.** Com `DOMAIN` vazio, `docker compose config` falha com "Defina DOMAIN". Com o `.env.example`, não aparece `5432:5432` e aparece `TZ: America/Sao_Paulo`. `grep -n umask scripts/backup.sh` → linha presente. No projeto de teste (`COMPOSE_PROJECT_NAME=estoque-teste`), subir e conferir que o log do app mostra horário `-03:00`; o backup gerado tem permissão `-rw-------`.
- [ ] **Passo 4:** commit "Docker: fuso de Brasília, banco sem porta publicada, DOMAIN obrigatório e backup privado (auditoria #9, #27, #31, #32)".

### Tarefa 3: unidade de produto já vendido ou usado em OS não muda (#38)

**Arquivos:**
- Modificar: `src/main/java/com/estoque/repository/VendaRepository.java`. Adicionar `@Query("select count(i) > 0 from ItemVenda i where i.produto.id = :id") boolean existeItemComProduto(@Param("id") Long produtoId)`.
- Modificar: `src/main/java/com/estoque/repository/OrdemServicoRepository.java`. Mesma consulta sobre `ItemOrdemServico`.
- Modificar: `src/main/java/com/estoque/service/ProdutoService.java` (`atualizar`, linha 46). Se `req.unidade()` (nulo = UN) for diferente da unidade atual e houver item de venda ou de OS → `BusinessException("Não é possível mudar a unidade de %s: o produto já foi vendido ou usado em OS")`.
- Teste: `src/test/java/com/estoque/web/DevolucaoIntegrationTest.java` (ou um `ProdutoIntegrationTest`, se já existir um teste de atualização de produto).

- [ ] **Passo 1: escrever os testes que falham.**
  - `trocarUnidadeDeProdutoJaVendidoDa422`: produto KG com entrada `"10"`, venda de `1.5`, entrada `"0.5"` (saldo 9, inteiro). `produtoService.atualizar(id, …UnidadeMedida.UN)` lança `BusinessException` com a mensagem contendo "já foi vendido". Depois, cancelar a venda → 200 e saldo `10.5`. É o probe #38a com a nova regra.
  - `trocarUnidadeDeProdutoUsadoEmOsDa422`: mesmo cenário com um item de OS aberta.
  - `trocarUnidadeDeProdutoSoComEntradasContinuaPermitido`: produto UN com entrada 5 → trocar para KG → ok (Foco 2).
- [ ] **Passo 2:** `mvn test -Dtest=DevolucaoIntegrationTest` → os 2 primeiros FALHAM.
- [ ] **Passo 3:** implementar.
- [ ] **Passo 4:** `mvn test` → verde (conferir que `QuantidadeDecimalIntegrationTest` e `ProdutoTest` não dependem de trocar a unidade de produto vendido; se algum depender, ajustar o cenário, não a regra).
- [ ] **Passo 5:** commit "Recusa trocar a unidade de produto já vendido ou usado em OS (auditoria #38)".

### Tarefa 4: reembolso não-dinheiro limitado ao que o caixa recebeu (#39). Bloqueada por D1 (escrita para a opção A)

**Arquivos:**
- Modificar: `src/main/java/com/estoque/service/DevolucaoService.java:119-131`. Ler `recebidoPorForma(caixa.getId())` **antes** de aplicar (já é lido para dinheiro). Para cada forma ≠ DINHEIRO: se `devolucao.reembolsadoEm(forma) > recebido.getOrDefault(forma, ZERO)` → `BusinessException("Reembolso de %s em %s maior que o recebido nessa forma no caixa %d: reembolse em dinheiro ou em outra forma")`. A regra de dinheiro fica como está.
- Modificar: `src/test/java/com/estoque/web/DevolucaoIntegrationTest.java:353-375` (`caixaDaVendaFechadoReembolsoSaiDoCaixaDoAdmin`, que hoje afirma PIX = -50).

- [ ] **Passo 1: escrever e ajustar os testes.**
  - No teste existente: o cancelamento sem `reembolsos` (padrão = formas da venda, PIX) no caixa do ADMIN sem vendas em PIX → 422 com "maior que o recebido". O mesmo cancelamento com `"reembolsos":[{"forma":"DINHEIRO","valor":50}]` e fundo de troco 50 → 200. O fechamento do ADMIN contando DINHEIRO 0 tem `diferenca == 0` (probe #39).
  - Novo `devolucaoComDuasFormasConfereCadaUma` (Foco 3): o caixa recebeu 30 em DEBITO; reembolso de 20 DEBITO + 20 CREDITO → 422 mencionando CREDITO.
- [ ] **Passo 2:** `mvn test -Dtest=DevolucaoIntegrationTest` → FALHA.
- [ ] **Passo 3:** implementar.
- [ ] **Passo 4:** `mvn test` → verde.
- [ ] **Passo 5:** commit "Limita o reembolso de cada forma ao que o caixa recebeu nela (auditoria #39)".

### Tarefa 5: F5 com erro do servidor não apaga a venda em andamento (#42)

**Arquivos:**
- Modificar: `frontend/src/auth/sessao.ts`. Adicionar `apagarCredenciais(): void` (remove só `estoque-os.sessao`) e `acaoAposFalhaNoF5(status: number): 'manter' | 'sair'` (`401` → `'sair'`; qualquer outro, inclusive 0, 429 e 5xx → `'manter'`). `apagarSessao()` continua apagando tudo e é usada no logout e na troca de usuário.
- Modificar: `frontend/src/auth/AuthContext.tsx:56-62`. `'sair'` → `apagarCredenciais()`. `'manter'` → `setAviso(...)` e mantém a sessão salva. No login, se a sessão salva for de **outro** login, chamar `apagarSessao()` antes de `salvarSessao` (Foco 4).
- Teste: `frontend/src/auth/sessao.test.ts` (criar ou estender).

- [ ] **Passo 1: escrever os testes que falham (vitest).**
  - `acaoAposFalhaNoF5`: `401 → 'sair'`; `0, 429, 500, 502, 503 → 'manter'`.
  - `apagarCredenciais`: com `estoque-os.sessao` e `estoque-os.venda` salvos, só a sessão some.
  - `apagarSessao`: continua apagando as duas (comportamento do logout preservado).
- [ ] **Passo 2:** `cd frontend; npm test -- sessao` → FALHA.
- [ ] **Passo 3:** implementar.
- [ ] **Passo 4:** `npm test` e `npm run build` → verdes.
- [ ] **Passo 5:** commit "F5 com erro do servidor mantém a venda em andamento e a chave de idempotência (auditoria #42)".

### Tarefa 6: restauração segura (#44)

**Arquivos:**
- Modificar: `scripts/restaurar.sh`. Logo após validar o gzip, copiar `$ARQUIVO` para `$(mktemp)` (com `trap` que apaga a cópia na saída) e usar a cópia nos passos seguintes. Guardar o caminho do backup de segurança do passo 1 (o `backup.sh` passa a imprimir o caminho final na última linha, e o restaurar o lê). `trap ERR` imprime "Falhou: o estado anterior está em <backup de segurança>; restaure-o com scripts/restaurar.sh <arquivo>". Passo 4 com `psql --single-transaction`.
- Modificar: `scripts/backup.sh`. Última linha impressa = caminho do arquivo gerado (manter o resto da saída em stderr, se houver).

- [ ] **Passo 1: verificação que falha antes**, no projeto `estoque-teste` com um `.env.teste`: gerar um backup, `touch -d '20 days ago'` nele, `CONFIRMAR=sim ENV_FILE=.env.teste COMPOSE_PROJECT_NAME=estoque-teste scripts/restaurar.sh <arquivo>` → falha no passo 4 e o banco fica vazio (reproduz o #44).
- [ ] **Passo 2:** implementar.
- [ ] **Passo 3: verificar.** O mesmo comando restaura (o app sobe e `GET /actuator/health` = UP). Uma restauração com um dump truncado (`head -c 2000 | gzip`) falha no passo 4, imprime o caminho do backup de segurança e, depois de restaurar esse backup, o banco volta ao estado anterior.
- [ ] **Passo 4:** commit "Restauração não perde o próprio arquivo e informa como voltar em caso de falha (auditoria #44)".

### Tarefa 7: dados de demonstração só fora da produção (#45)

**Arquivos:**
- Modificar: `scripts/dados-demo.sh`. Antes de qualquer `curl`: se `API` não casar com `^https?://(localhost|127\.0\.0\.1)(:[0-9]+)?(/|$)` e `CONFIRMAR_PRODUCAO` ≠ `sim` → mensagem e `exit 1`. A senha do caixa vem de `SENHA_CAIXA` (obrigatória, `${SENHA_CAIXA:?...}`). As credenciais do curl vão por `-K` com um arquivo temporário `umask 077` em vez de `-u` na linha de comando.

- [ ] **Passo 1: verificação que falha antes.** `API=https://exemplo.com.br bash scripts/dados-demo.sh` tenta conectar.
- [ ] **Passo 2:** implementar.
- [ ] **Passo 3: verificar.** O mesmo comando sai com código 1 e a mensagem, sem chamar o curl. `API=http://localhost:8080 SENHA_CAIXA=... bash scripts/dados-demo.sh` contra `mvn spring-boot:run` cria os dados.
- [ ] **Passo 4:** commit "dados-demo.sh recusa rodar contra a produção e não expõe senhas (auditoria #45)".

### Tarefa 8: fechamento do lote

- [ ] `mvn test` e `cd frontend; npm test; npm run build` → verdes (conferir as contagens contra a linha de base: 285 e 140, mais os testes novos).
- [ ] `AUDITORIA.md`, seção Revalidação: marcar #9, #10, #26, #27, #31, #32, #37, #38, #39, #42, #44 e #45 como "Resolvido em `<commit>`".
- [ ] `PROGRESSO.md`: entrada do lote 1 e o que fica para o lote 2 (#36, #41, #43, e depois o backlog por área).
- [ ] Apagar `plans/pending/probe-auditoria/` (os cenários viraram testes de verdade).
- [ ] Commit "Fecha o lote 1 da auditoria: bloqueadores da homologação".
