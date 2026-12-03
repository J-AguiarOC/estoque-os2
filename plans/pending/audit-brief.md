# Brief para os revisores da auditoria (etapas 3–7)

Você revisa **um módulo** do projeto estoque-os2 (Spring Boot 3.5, Java 25, JPA, Flyway, PostgreSQL em produção e H2 nos testes; frontend React + TS). **Somente leitura:** não edite nenhum arquivo e não rode comandos que alterem algo.

## O que procurar (por ordem)
1. Valores e dinheiro errados: arredondamento, rateio, sinal, soma por forma de pagamento, `BigDecimal` comparado com `equals` em vez de `compareTo`.
2. Concorrência: falta de `FOR UPDATE`, ordem de travas diferente da documentada (caixa → venda → produtos por id → contador), leitura antes da trava, check-then-act.
3. Autorização: rota sem regra no `SecurityConfig` (a primeira regra que casa vence), recurso de outro operador acessível (o esperado é 404), perfil com permissão demais.
4. Validação e entrada: `null` em lista, tamanho sem limite, quantidade fora de `Quantidade.de`/`Produto.validarQuantidade`, 500 onde deveria ser 400/404/409/422.
5. Injeção e saída: HTML sem escape, CSV sem proteção de fórmula, SQL concatenado, dado pessoal (CPF/CNPJ) exposto sem necessidade.
6. SQL que pode se comportar diferente no PostgreSQL e no H2 (`MODE=PostgreSQL`).
7. Regra nova sem teste (a regra do projeto é "toda regra nova tem teste").

## Regras do projeto (violá-las é achado)
- Estoque só muda via `EstoqueService.aplicar`, com a linha do produto travada.
- A API devolve records (DTOs), nunca entidades; `open-in-view` desligado.
- Erros em RFC 7807: 400 validação, 404 `NotFoundException`, 409 `ConflictException`, 422 `BusinessException`.
- Dinheiro em `Dinheiro.de` (2 casas); quantidade em `Quantidade.de` (3 casas, recusa mais casas).
- Schema só por Flyway; nunca editar uma migração já aplicada.

## Já conhecido: NÃO repetir
Itens #1–35 da `AUDITORIA.md`, sobretudo: #3 (a OS não é travada no `finalizar`), #6 (testes só em H2), #9 (fuso/`LocalDateTime.now()`), #10 (perfil padrão dev), #11 (CSRF desligado; senha no `sessionStorage`), #18 (`aplicar` não confere a trava), #19 (mensagem de `DataIntegrityViolation`), #22 (`LIKE` sem escape), #26 (Swagger público), #27–#32 (Docker e backup). Os novos começam no #36. Se um item antigo piorou com o código novo, diga "agrava #N" em vez de criar outro.

## Gravidade
- **Alta:** explorável ou corrompe dados ou valores em uso normal.
- **Média:** falha real em cenário plausível, ou lacuna que esconde regressões.
- **Baixa:** endurecimento, caso raro ou qualidade.

## Formato de saída (só isto, no máximo 15 linhas por módulo)
Uma linha por achado, pronta para a tabela:
`| ? | **[Categoria]** descrição curta com o cenário concreto | `arquivo.java:linha` | Gravidade | Correção sugerida |`
E, para cada achado alto ou médio, uma linha `Evidência:` com o trecho ou o raciocínio que prova o problema, marcado como **verificado** (você leu o código que o prova) ou **suspeita** (precisa de teste).
No fim, uma linha "Verificado e sem problema:" com o que você conferiu e estava certo. Nada de resumo do código.
