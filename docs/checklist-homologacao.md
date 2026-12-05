# Checklist de homologação

Roteiro para conferir, junto com a loja, que o sistema faz o que o escopo combinou, no ambiente onde vai funcionar (servidor, terminais, impressora e leitor reais). Cada item tem os passos, o resultado esperado e o espaço para anotar o que aconteceu.

**Como preencher:** marque **Passou** ou **Falhou** em cada item. Se falhou, descreva o que aconteceu em "Observação" (texto da mensagem, horário, terminal). Um item que falhou volta para correção e é refeito.

| | |
|---|---|
| Loja | |
| Endereço do sistema | |
| Versão (commit) | |
| Data dos testes | |
| Responsável pela loja | |
| Responsável técnico | |

**Antes de começar**

- [ ] Sistema instalado conforme o `docs/guia-implantacao.md`, com HTTPS funcionando nos terminais (sem aviso de certificado).
- [ ] Usuários de teste criados: um ADMIN, um VENDAS, dois CAIXA (`caixa1` e `caixa2`, para o cenário 3) e um ESTOQUE.
- [ ] Produtos de teste cadastrados com código de barras, preço e estoque conhecidos (ex.: A com 10 un., B com 10 un., C com 5 un., D com **1** un.).
- [ ] Impressora térmica e leitor de código de barras ligados no terminal do caixa.

Os cenários 1 a 7 também rodam automaticamente a cada versão (`CenariosAceiteIntegrationTest`, junto com a suíte de testes). Aqui eles são feitos à mão, na tela, com os equipamentos da loja.

---

## Parte A — Cenários de aceite do escopo (seção 9)

### Cenário 1 — Venda com 3 itens e pagamento misto finaliza, baixa o estoque e imprime o comprovante

**Passos:** entre como `caixa1`, abra o caixa com R$ 100,00 de fundo. Leia A, B e C com o leitor. Tecle F4, lance uma parte em PIX (2) e o resto em dinheiro (1), entregando mais que o necessário. Finalize e imprima (Enter).

**Esperado:** "Venda nº … concluída" com o troco certo. O comprovante sai na impressora térmica, numa tira só, com os 3 itens, as duas formas de pagamento, o troco e a frase de que não tem valor fiscal. Em **Produtos**, o estoque de A, B e C caiu na quantidade vendida.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 2 — Venda acima do estoque é recusada e nada é baixado

**Passos:** anote o estoque de C. Inclua C com quantidade maior que o estoque (ex.: `9*` antes do código) e um item A. Finalize com qualquer forma.

**Esperado:** "Venda recusada: estoque insuficiente", mostrando quanto falta de C. Em **Produtos**, o estoque de A e de C não mudou. Em **Vendas**, nenhuma venda nova.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 3 — Duas vendas simultâneas do último item: somente uma conclui

**Passos:** dois terminais, `caixa1` e `caixa2`, cada um com o próprio caixa aberto. Os dois incluem o produto D (estoque 1) e abrem o pagamento. Combinem e finalizem ao mesmo tempo.

**Esperado:** uma venda conclui; a outra recebe "estoque insuficiente" e não registra nada. O estoque de D fica em 0, nunca negativo.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 4 — Cancelamento pelo ADMIN devolve o estoque e fica registrado no histórico

**Passos:** entre como ADMIN, com um caixa aberto. Em **Vendas**, abra a venda do cenário 1 → **Detalhes** → **Cancelar venda**, com um motivo.

**Esperado:** a venda aparece como "cancelada", com o motivo, quem cancelou e quando. O estoque de A, B e C volta ao que era antes da venda. Em **Auditoria**, aparece o cancelamento. O comprovante reimpresso mostra "VENDA CANCELADA".

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 5 — O perfil CAIXA não consegue cancelar venda, alterar preço nem ver o custo

**Passos:** entre como `caixa1`.
1. Em **Vendas** → **Detalhes** de uma venda: procure "Cancelar venda" e "Devolver itens".
2. Na tela de venda, inclua um produto e tente editar a coluna **Preço**.
3. Procure o preço de custo em qualquer tela (o menu **Produtos** nem aparece para o CAIXA).

**Esperado:** nenhum botão de cancelar ou devolver; o preço não é editável; o custo não aparece em lugar nenhum.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 6 — O fechamento mostra valor esperado, valor contado e diferença

**Passos:** com o caixa de `caixa1` (vendas dos cenários anteriores), faça uma **Sangria** e um **Suprimento**. Conte a gaveta de verdade e **Fechar caixa**, digitando o contado de cada forma. De propósito, digite R$ 2,00 a menos no dinheiro.

**Esperado:** depois de fechar, cada forma mostra esperado, contado e diferença; o dinheiro mostra "falta de R$ 2,00" e as outras formas conferem. **Imprimir fechamento** sai na impressora, com a conta do dinheiro e as linhas para assinatura.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### Cenário 7 — Duplo clique em Finalizar não gera duas vendas

**Passos:** monte uma venda, abra o pagamento e, com o valor completo, clique duas vezes seguidas e rápido em **Finalizar** (ou tecle Enter duas vezes).

**Esperado:** uma venda só. Em **Vendas**, o número seguinte ao da última, sem venda repetida; o estoque cai uma vez só.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

---

## Parte B — Critérios das fases do escopo

### B1 — Produto localizado pelo leitor (fase 1)

**Passos:** leia, com o leitor da loja, 5 produtos diferentes do cadastro real (inclua um código que comece com zero, se houver).

**Esperado:** cada leitura inclui o produto certo, sem digitar nada.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### B2 — Operador conclui 10 vendas de teste sem ajuda (fase 3)

**Passos:** um operador da loja, depois do treinamento, faz 10 vendas variadas (com leitor, por nome, com quantidade, com desconto, com cliente, pagamento misto, troco), sem ajuda de ninguém.

**Esperado:** as 10 vendas concluídas e conferidas em **Vendas**.

Vendas concluídas sem ajuda: ____ de 10. Dúvidas que apareceram: ______________________________

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### B3 — Fechamento confere com a contagem física (fase 4)

**Passos:** depois de um período de vendas reais ou de teste, feche o caixa contando a gaveta e somando os comprovantes de PIX e cartão.

**Esperado:** o contado bate com o esperado (ou a diferença tem explicação). O relatório **Relatórios → Fechamentos de caixa** mostra os mesmos valores.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

---

## Parte C — Demais funções

### C1 — Ordem de serviço do início ao fim

**Passos:** como VENDAS, **Nova OS** com cliente do cadastro, uma peça com estoque e mão de obra. **Iniciar**, **Aguardar peças**, **Retomar**, **Finalizar**. Imprima a OS.

**Esperado:** as peças saem do estoque só na finalização; a OS finalizada não aceita mais mudanças; a via impressa sai com peças, mão de obra e total.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C2 — Devolução parcial

**Passos:** como ADMIN, numa venda de 2 unidades de A, **Devolver itens** de 1 unidade, com motivo.

**Esperado:** 1 unidade volta ao estoque; a venda mostra o valor devolvido; o caixa registra o reembolso na forma certa.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C3 — Usuários e permissões

**Passos:** como ADMIN, em **Usuários**: crie um usuário CAIXA, entre com ele em outro terminal, depois **desative** o usuário e tente usar o sistema com ele. Redefina a senha de outro usuário.

**Esperado:** o usuário desativado não consegue mais entrar; a senha nova funciona e a antiga não. Tudo aparece em **Auditoria**, sem mostrar senha.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C4 — Desconto acima do limite

**Passos:** como CAIXA, dê um desconto acima do limite combinado (hoje 10%) e finalize. Depois, como ADMIN, faça a mesma venda.

**Esperado:** o CAIXA recebe "acima do limite … só o ADMIN autoriza" e nada é registrado; a venda do ADMIN conclui e aparece em **Auditoria**.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C5 — Relatórios e exportação

**Passos:** em **Relatórios**, com o período dos testes, abra as abas **Vendas**, **Mais vendidos**, **Cancelamentos e devoluções** e **Fechamentos de caixa**; exporte uma delas em CSV e abra no Excel.

**Esperado:** os números batem com as vendas feitas no teste; o CSV abre no Excel com acentos e valores certos (vírgula decimal).

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C6 — Backup e restauração

**Passos:** com o responsável técnico, rode o backup, confira que a cópia foi para fora do servidor e restaure num ambiente de teste (guia de implantação, seção "Restauração").

**Esperado:** o sistema restaurado mostra as vendas e os produtos do momento do backup; a próxima venda continua a numeração.

Onde fica a cópia externa: ______________________________

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

### C7 — Contingência

**Passos:** combine o que fazer se a internet ou o servidor caírem (ex.: anotar as vendas em papel e lançar depois). Desligue a rede de um terminal no meio de uma venda e religue.

**Esperado:** a venda em andamento continua na tela depois que a rede volta; finalizar de novo não duplica. Procedimento de contingência combinado e escrito.

- [ ] Passou  - [ ] Falhou — Observação: ______________________________________________

---

## Pendências encontradas

| Nº | Item | Descrição | Prazo | Resolvido em |
|---|---|---|---|---|
| | | | | |
| | | | | |
| | | | | |

## Aceite

Declaro que os itens acima foram testados no ambiente da loja e que o sistema está aceito para entrar em produção, com as pendências listadas acima (se houver).

| | Nome | Assinatura | Data |
|---|---|---|---|
| Pela loja | | | |
| Responsável técnico | | | |
