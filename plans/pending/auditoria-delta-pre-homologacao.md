# Auditoria delta antes da homologação (etapa 8)
Ticket: <criar> · Base: plano genérico `auditoria-de-codigo.md`, adaptado a este repositório
Status: **proposta, aguardando aprovação** (o CLAUDE.md pede plano aprovado para mudanças grandes)

## Por que "delta" e não "completa"
A `AUDITORIA.md` existente cobre só o código até o commit `177fd7d` (fim da etapa 2), com 35 itens, dos quais 2 foram resolvidos e 2 estão parciais. Depois disso entraram, **sem auditoria**:
- etapa 3: quantidades decimais, código de barras (V4, V8)
- etapa 4: caixa, venda, cancelamento e devolução (V5–V7), ou seja, o núcleo que mexe com dinheiro
- etapa 5: frontend React (47 arquivos), clientes com documento (V9, dado pessoal)
- etapa 6: relatórios de vendas e CSV, comprovante e cupom em HTML
- etapa 7: Caddy, CSP, `Dockerfile.proxy`, scripts de backup e restauração

Reauditar tudo do zero gastaria tokens com o que já foi revisto. O plano fica assim: (A) **revalidar** os itens abertos contra o código atual e (B) **auditar só o código novo**, por risco.

## Simulação executada (só leitura, 2026-12-03)
O que foi feito nesta sessão, sem alterar nada: inventário do repositório, leitura da `AUDITORIA.md`, das pendências do `PROGRESSO.md` e de 6 arquivos-chave, mais uma revalidação por amostragem.

### Fase 1 simulada: revalidação de itens abertos (amostra de 10 de 31)
| # | Item | Situação hoje | Evidência |
| --- | --- | --- | --- |
| 10 | Perfil padrão `dev` (H2 + admin123 se subir sem perfil) | **Aberto** | verified: `application.yml:5` `default: dev` |
| 26 | Swagger público em produção | **Aberto** | verified: `SecurityConfig.java:57` `permitAll()` |
| 27 | Porta 5432 do Postgres publicada | **Aberto** | verified: `docker-compose.yml:11-12` |
| 31 | `DOMAIN` cai em `localhost` | **Aberto** | verified: `docker-compose.yml:54` `${DOMAIN:-localhost}` |
| 32 | Dump de backup sem `umask 077` | **Aberto** | verified: `grep umask scripts/backup.sh` sem resultado |
| 17 | Corrida no "último ADMIN" | **Aberto** | verified: `UsuarioService.java:62`, contagem sem trava |
| 18 | `EstoqueService.aplicar` não confere a trava | **Aberto, impacto maior** | verified: `EstoqueService.java:54-55`. belief: agora venda e devolução também chamam o método; conferir se todas travam antes |
| 11 | CSRF desligado + HTTP Basic | **Parcial?** | verified: `SecurityConfig.java:48,53`. belief: o front manda `X-Requested-With`, o que no Spring suprime o prompt nativo; falta ver onde o front guarda a credencial |
| 8 | Sem testes de usuário | **Provavelmente resolvido** | belief: existe `UsuarioIntegrationTest.java`; ler antes de fechar |
| 20 | `sort` inválido dá 500 | **Provavelmente resolvido** | belief: `PROGRESSO.md`, correção de 2026-12-02; confirmar com teste |

Leitura da amostra: 7 de 10 continuam abertos. Desses, 5 (#10, #26, #27, #31, #32) são de configuração de produção e precisam estar resolvidos **antes** do deploy da etapa 8. Isso já justifica a auditoria.

### Fase 2 simulada: mapa de risco do código novo
| Prioridade | Módulo | Por que | Tamanho aprox. |
| --- | --- | --- | --- |
| 1 | `Venda` + `VendaService` + `DevolucaoService` + `util/Rateio` | Dinheiro, travas em 3 níveis, idempotência, rateio de desconto | ~50 KB |
| 2 | `Caixa` + `CaixaService` + `ConferenciaCaixa` | Dinheiro, posse de caixa (alheio = 404), sangria e fechamento | ~20 KB |
| 3 | `SecurityConfig` (regras novas de CAIXA, clientes, relatórios) + `frontend/src/api` e `auth` | Autorização de rotas novas; credencial no navegador | ~15 KB + front |
| 4 | `Cliente` + `Documento` (V9) | Dado pessoal (CPF/CNPJ): exposição, validação, LGPD | ~8 KB |
| 5 | `Comprovante`, `Cupom`, `ComprovanteFechamento`, `Csv` | HTML gerado com dados do usuário (XSS), injeção de fórmula | ~15 KB |
| 6 | `RelatorioVendasService/Repository/Csv/Controller` | Consultas novas só testadas no H2; volume e desempenho | ~45 KB |
| 7 | `Caddyfile`, `Dockerfile.proxy`, `scripts/*` | CSP, cabeçalhos, backup e restauração | ~8 KB |

Pendência conhecida que vira item da auditoria: **V5–V9 e as consultas novas rodaram só no H2** (`PROGRESSO.md`, etapas 4–6). É o item #6 da auditoria antiga, agora com muito mais SQL em jogo.

## Fases (execução, após aprovação)

### Fase 0: Preparação
Verified when: branch `auditoria/pre-homologacao` criada a partir de `etapa7/implantacao`; `mvn test` e `npm test` verdes como linha de base.

#### Step 0.1: Linha de base (Size: XS)
- Acceptance criteria: `mvn test` e `cd frontend && npm test && npm run build` passam; `/usage` anotado
- Verification command: `mvn test`
- Files likely touched: nenhum
- Test seams: suíte existente
- Blocked by: gate

### Fase 1: Revalidação dos 31 itens abertos (inline, barato)
Verified when: cada item da `AUDITORIA.md` tem uma situação (aberto / resolvido em `<commit>` / parcial), com evidência.

#### Step 1.1: Revalidar (Size: S)
- Acceptance criteria: para cada item, a leitura ou o comando que o confirma; nenhum item fechado sem evidência
- Verification command: `grep`/leitura por item; testes quando o item for comportamento
- Files likely touched: `AUDITORIA.md` (nova coluna "Situação em <data>")
- Test seams: n/a
- Blocked by: 0.1

### Fase 2: Ferramentas automáticas (sem gastar tokens)
#### Step 2.1: Varredura (Size: S)
- Acceptance criteria: `npm audit` no frontend; auditoria de dependências Maven; scan de segredos no histórico do git (`.env` está no `.gitignore`, confirmar que nunca foi commitado); ferramentas conforme a Q4
- Verification command: os comandos acima, com a saída resumida em `AUDITORIA.md § Automático`
- Files likely touched: `AUDITORIA.md`
- Test seams: n/a
- Blocked by: 0.1

### Fase 3: Piloto, módulo 1 (venda e devolução)
#### Step 3.1: Auditar venda e devolução (Size: S)
- Acceptance criteria: achados no formato da `AUDITORIA.md`; brief ajustado; custo do módulo medido em `/usage`
- Verification command: 2 achados conferidos à mão; `mvn test -Dtest=VendaIntegrationTest,DevolucaoIntegrationTest`
- Files likely touched: `AUDITORIA.md`, `plans/pending/audit-brief.md`
- Test seams: `VendaIntegrationTest`, `DevolucaoIntegrationTest`, `VendaTest`
- Blocked by: 1.1

### Fase 4: Módulos 2–7 (subagentes somente leitura, 2 por lote)
#### Step 4.1: Lote A, caixa + segurança e front (Size: S)
- Blocked by: 3.1
#### Step 4.2: Lote B, clientes + comprovantes e CSV (Size: S)
- Blocked by: 3.1
#### Step 4.3: Lote C, relatórios + infraestrutura (Size: S)
- Blocked by: 3.1
Para cada lote: acceptance criteria = achados gravados e módulos marcados; verification = contagem vs. mapa.

### Fase 5: Verificação
#### Step 5.1: Verificar os achados altos e médios (Size: M)
- Acceptance criteria: cada achado alto ou médio tem a refutação tentada; afirmações de concorrência e SQL provadas com teste ou probe (H2 e, conforme a Q3, PostgreSQL descartável); regras de perfil provadas nos dois sentidos (403 e 2xx)
- Verification command: testes descartáveis, rodados com `mvn test -Dtest=...`
- Files likely touched: `AUDITORIA.md`; testes-probe **não commitados**
- Test seams: `IntegrationTestBase`
- Blocked by: 4.*

### Fase 6: Relatório e lotes de correção
#### Step 6.1: Consolidar (Size: S)
- Acceptance criteria: `AUDITORIA.md` atualizada (itens antigos com situação, itens novos #36+); lista "bloqueia a homologação" separada do resto; lotes de correção propostos
- Verification command: cada item aponta para evidência
- Files likely touched: `AUDITORIA.md`, `PROGRESSO.md`
- Test seams: n/a
- Blocked by: 5.1

## Controle de tokens
| Fase | Executor | Modelo / esforço | Observação |
| --- | --- | --- | --- |
| 0–2 | Sessão principal | Sonnet, `medium` | Saída do `mvn test` filtrada (hook ou `| tail -60`) |
| 3 | Sessão principal | Sonnet, `high` | É o módulo mais crítico; mede o custo |
| 4 | Subagentes read-only | Sonnet, `medium` | `/clear` na principal entre lotes; estado só na `AUDITORIA.md` |
| 5 | 1 Verifier por achado alto | Opus, `high` | Recebe só o achado e o caminho de código |
| 6 | Sessão principal | Sonnet, `medium` | Lê a `AUDITORIA.md`, não as transcrições |

Economia já embutida: não reauditar o que a auditoria antiga cobriu e está igual; o frontend entra só em `api/`, `auth/` e `util/` (onde estão a credencial, as permissões e o dinheiro), não nas telas.

## Decision log (recomendações)
| Decisão | Opção | Por quê |
| --- | --- | --- |
| Arquivo de estado | Estender a `AUDITORIA.md` existente (#36+) | Mantém a numeração, o formato e o histórico que o projeto já usa |
| Escopo | Delta + revalidação | A auditoria antiga ainda vale para o código que não mudou |
| Piloto | Venda e devolução | Maior risco (dinheiro + travas) e maior volume |
| Correções | Fora da auditoria; lotes depois, com teste primeiro | Regra do projeto: "toda regra nova tem teste"; commits pequenos |

## Not yet specified
- Fase 2: ferramentas extras (Semgrep, gitleaks) dependem da Q4
- Fase 5: validar no PostgreSQL depende da Q3 (Testcontainers é dependência nova; o CLAUDE.md exige perguntar)
- Lotes de correção: fog até o relatório

## Always / Never
- Always: somente leitura até a Fase 6; evidência por item; `mvn test` verde no fim
- Never: editar migração aplicada; adicionar dependência sem aprovação; mudar código de produção durante a auditoria; usar o `.env` real ou o banco de produção em probes

## Progress
| Fase | Status |
| --- | --- |
| Simulação (inventário, amostra, mapa) | feita 2026-12-03 |
| 0 Linha de base | feita: 285 testes backend, 140 frontend, build ok |
| 1 Revalidação | feita: 35/35 com evidência |
| 2 Automático | feita: npm limpo, sem segredos, #36 e #37 |
| 3 Piloto | feita: #38–#40 |
| 4 Lotes | feita: A, B e C → #41–#62 |
| 5 Verificação | feita: 5 probes (3 confirmaram, 2 refutaram); PostgreSQL não rodado (nenhum achado depende dele) |
| 6 Relatório | feita: `AUDITORIA.md`; lote 1 em `2026-12-03-lote1-bloqueadores-homologacao.md` |

## Gate de perguntas ("sim" aceita a recomendação)
1. **Q1 Escopo:** fazer a auditoria delta (revalidar os 31 itens + auditar o código das etapas 3–7), e não uma auditoria do zero?
2. **Q2 Momento:** fazer a auditoria antes da etapa 8 (homologação), já que 5 itens abertos são de configuração de produção?
3. **Q3 PostgreSQL:** validar as migrações e consultas novas num PostgreSQL descartável via Docker Compose (projeto `estoque-teste`, como na etapa 7), **sem** Testcontainers por enquanto?
4. **Q4 Ferramentas:** usar só o que já existe (`npm audit`, `mvn dependency`, `git log` para segredos), sem instalar Semgrep ou gitleaks?
5. **Q5 Correções:** a auditoria só registra; os itens que bloqueiam a homologação viram o primeiro lote de correção, num plano próprio?
6. **Q6 Branch:** trabalhar em `auditoria/pre-homologacao`, criada a partir de `etapa7/implantacao`?

Premissas (corrija ou sigo com elas): a branch atual é a `etapa7/implantacao`, sem trabalho pendente (o git não pôde ser consultado nesta sessão); Java 25 e Maven funcionam na sua máquina; o `.env` da pasta é de teste.
Fora de escopo: corrigir código, telas do frontend fora de `api/`, `auth/` e `util/`, e o teste com operador da etapa 8.
