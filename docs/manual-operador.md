# Manual do operador

Passo a passo para usar o sistema no balcão: entrar, abrir o caixa, vender, dar desconto, identificar o cliente, fechar o caixa e cuidar das ordens de serviço. As partes marcadas **(ADMIN)** só aparecem para o administrador.

O sistema abre no navegador (Chrome ou Edge), no endereço que o responsável pela instalação passar (ex.: `https://pdv.minhaloja.com.br`).

---

## 1. Entrar e sair

1. Digite o **Usuário** e a **Senha** e clique em **Entrar**.
2. Quem vende cai direto na tela **Venda**. Quem cuida do estoque cai em **Produtos**.
3. No alto da tela ficam o menu (só com o que o seu perfil pode usar), o seu nome e o botão **Sair**.

- O sistema pede a senha de novo depois de **30 minutos sem uso** ou **12 horas** depois de entrar. Se havia uma venda na tela, ela volta quando você entra de novo com o mesmo usuário.
- **Sair** apaga a venda que estiver em andamento. Termine ou cancele a venda antes de sair.
- Errou a senha 5 vezes? O login fica bloqueado por 15 minutos. Se esqueceu a senha, peça ao administrador uma nova.

---

## 2. Abrir o caixa

Sem caixa aberto não dá para vender. Cada operador tem o seu caixa.

1. Abra a tela **Venda** (ou **Caixa**). Aparece "Nenhum caixa aberto".
2. Conte o dinheiro que já está na gaveta e digite em **Fundo de troco (R$)**.
3. Clique em **Abrir caixa**.

No alto da tela de venda aparece "Caixa nº … aberto em …" com o seu nome.

---

## 3. Vender

A tela de venda foi feita para o teclado. Os atalhos ficam no rodapé:

| Tecla | O que faz |
|---|---|
| **F2** | volta para o campo do código |
| **F3** | muda a quantidade do item selecionado |
| **F8** | desconto na venda |
| **F9** | cliente da venda |
| **F4** | abre o pagamento; dentro dele, finaliza |
| **↑ ↓** | escolhe o item da lista |
| **Esc** | tira o item selecionado (ou fecha o que estiver aberto) |
| **Ctrl + Z** | desfaz o último item tirado |

### 3.1 Incluir os produtos

- **Com o leitor:** leia o código de barras. O produto entra com quantidade 1. Pode ler o próximo em seguida.
- **Sem o leitor:** digite o código, o SKU ou parte do nome e tecle **Enter**. Se aparecer uma lista, escolha com **↑ ↓** e **Enter**.
- **Várias unidades de uma vez:** digite a quantidade e um asterisco antes do código. Exemplo: `5*7891234567895` inclui 5 unidades.
- Ler o mesmo produto de novo soma na mesma linha.

### 3.2 Mudar a quantidade

Selecione o item (**↑ ↓** ou clique na linha), tecle **F3**, digite a nova quantidade e **Enter**.

- Produtos vendidos por unidade (UN) ou grama (G) só aceitam número inteiro.
- Produtos vendidos por quilo (KG), metro (M) ou litro (L) aceitam até 3 casas depois da vírgula. Exemplo: `1,250` para 1 quilo e 250 gramas.

### 3.3 Tirar um item

Selecione o item e tecle **Esc** (ou clique no **×** da linha). Tirou o errado? **Ctrl + Z** põe de volta.

### 3.4 Desconto

- **No item:** clique na coluna **Desconto (R$)** do item, digite e **Enter**.
- **Na venda inteira:** tecle **F8**, digite e **Enter**.
- Os dois aceitam valor em reais (`5,00`) ou porcentagem (`10%`).

Cada perfil tem um limite de desconto (hoje, 10% do valor da venda). Acima do limite, o sistema recusa ao finalizar com a mensagem "acima do limite … só o ADMIN autoriza": a venda com esse desconto precisa ser feita pelo administrador, no login dele.

Só o administrador muda o **preço** de um item. Para os outros perfis, a coluna de preço não é editável.

### 3.5 Cliente na venda (opcional)

1. Tecle **F9** (ou clique em **Identificar cliente**).
2. Digite ao menos 3 letras do nome ou o CPF/CNPJ completo. Se só um cliente aparecer, **Enter** escolhe; senão, clique nele.
3. Cliente novo? Clique em **Cadastrar cliente**: só o nome é obrigatório.

O nome do cliente sai no comprovante. Para tirar ou trocar, use os botões ao lado do nome. Por causa da LGPD, para quem não é administrador o CPF/CNPJ aparece com parte escondida.

### 3.6 Pagamento

1. Tecle **F4**. Abre a janela **Pagamento** com o total.
2. Escolha a forma pelo número: **1** Dinheiro, **2** PIX, **3** Débito, **4** Crédito. O valor já vem com o que falta pagar.
3. Confira ou mude o valor e tecle **Enter**.
   - **Dinheiro:** digite o valor que o cliente entregou. O sistema mostra o **Troco**.
   - **Pagamento misto:** depois da primeira forma, escolha a próxima. Exemplo: R$ 50,00 no PIX e o resto em dinheiro.
4. Quando "Falta" chegar a zero, tecle **Enter** (ou **F4**) para finalizar.

Na janela de pagamento: **Backspace** tira o último pagamento lançado e **Esc** volta para a venda sem perder nada.

PIX e cartão não podem passar do total; só o dinheiro dá troco.

### 3.7 Depois de finalizar

Aparece "Venda nº … concluída" com o troco.

- **Enter** imprime o comprovante (sai na impressora térmica pela janela de impressão do navegador).
- **Esc** limpa o aviso. Ler o próximo produto já começa a venda seguinte.

O comprovante **não tem valor fiscal**. A nota fiscal continua sendo emitida pelo meio que a loja já usa.

Clicar duas vezes em Finalizar, ou teclar Enter duas vezes, **não** gera duas vendas.

### 3.8 Faltou estoque

Se algum item não tiver estoque suficiente, aparece "Venda recusada: estoque insuficiente", com o que falta de cada item. **Nada foi baixado e nenhum pagamento foi registrado.**

- **Ajustar ao disponível** troca as quantidades pelo que existe. Confira e finalize de novo.
- Ou tire o item e avise o cliente.

### 3.9 Reimprimir um comprovante

Menu **Vendas** → ache a venda (pelos filtros **De**, **Até**, **Nº da venda**) → **Detalhes** → **Reimprimir comprovante**.

Quem tem perfil CAIXA vê só as próprias vendas.

---

## 4. Cancelar ou devolver uma venda (ADMIN)

A venda nunca é apagada: fica registrada como cancelada (ou com a devolução), com quem fez, quando e o motivo.

1. Menu **Vendas** → ache a venda → **Detalhes**.
2. Escolha:
   - **Cancelar venda:** todos os itens voltam ao estoque e o valor volta ao cliente nas formas em que ele pagou. Escreva o **Motivo** e clique em **Confirmar cancelamento**.
   - **Devolver itens:** informe quanto volta de cada item e o **Motivo**. Se a venda foi paga em mais de uma forma, diga quanto volta em cada uma (a soma tem de bater com o valor devolvido; se não bater, a mensagem mostra o valor certo).
3. O dinheiro devolvido sai do caixa em que a venda foi feita, se ele ainda estiver aberto. Se já foi fechado, sai do **seu** caixa aberto: abra um caixa antes, senão o sistema recusa.

O valor devolvido de um item já desconta a parte dele no desconto da venda.

---

## 5. Sangria e suprimento

Menu **Caixa**:

- **Sangria** é tirar dinheiro da gaveta (ex.: levar para o cofre). Não pode passar do dinheiro que há no caixa.
- **Suprimento** é pôr mais troco na gaveta.

Clique no botão, digite o **Valor (R$)** e o **Motivo** (obrigatório) e confirme. Tudo fica listado no caixa com data, valor, motivo e quem fez.

---

## 6. Fechar o caixa

No fim do turno:

1. Menu **Caixa** → **Fechar caixa**.
2. Conte e digite:
   - **Dinheiro:** tudo o que está na gaveta, **com** o fundo de troco;
   - **PIX**, **Débito** e **Crédito:** a soma dos comprovantes (ou do extrato) de cada forma.
   - Deixe em branco o que não houve. Se o extrato de PIX ou cartão ficou negativo por um estorno, digite com o sinal (ex.: `-50,00`).
3. **Observação** é opcional (ex.: "faltou R$ 2,00 de troco").
4. Clique em **Fechar caixa**.

Só depois de fechar aparece a conferência: para cada forma, o **esperado**, o **contado** e a **diferença** (sobra ou falta). Clique em **Imprimir fechamento** para conferir com a gaveta e assinar.

Caixa fechado não muda mais. Para vender de novo, **Abrir novo caixa**.

Esqueceu de fechar? O administrador consegue fechar o caixa de qualquer operador.

---

## 7. Ordens de serviço

Perfis VENDAS e ADMIN abrem e editam; o perfil ESTOQUE só consulta e finaliza.

### 7.1 Abrir

1. Menu **Ordens de serviço** → **Nova OS**.
2. **Cliente:** busque no cadastro (ao menos 3 letras) ou digite o nome em "ou nome do cliente (avulso)".
3. **Problema relatado.**
4. **Peças:** busque e inclua as peças, com a quantidade. O preço é o do cadastro; só o administrador muda.
5. **Mão de obra (R$).**
6. Clique em **Abrir OS**.

As peças **ainda não saem do estoque**: saem só na finalização.

### 7.2 Acompanhar

Na lista, clique em **Detalhes**. Conforme a situação, aparecem:

- **Iniciar** (começou o serviço);
- **Aguardar peças** e depois **Retomar**;
- **Editar** (cliente, problema, peças, mão de obra);
- **Imprimir** (via da OS);
- **Cancelar OS** (pede confirmação; não mexe no estoque, porque nada foi baixado).

### 7.3 Finalizar

1. **Detalhes** → **Finalizar**.
2. Descreva o **Serviço realizado** (opcional).
3. Confirme. As peças saem do estoque **todas de uma vez**. Se faltar alguma, nada é baixado e a mensagem lista o que falta.

OS finalizada ou cancelada não muda mais.

---

## 8. Quando algo dá errado

| O que aparece | O que fazer |
|---|---|
| "Nenhum produto ativo para …" | Confira o código. Produto novo precisa ser cadastrado por quem cuida do estoque. |
| O leitor não inclui o produto | Clique numa área vazia da tela de venda (o cursor volta para o campo do código) ou tecle **F2** e leia de novo. |
| "Venda recusada: estoque insuficiente" | Veja a seção 3.8. Nada foi baixado. |
| "Desconto … acima do limite …" | Diminua o desconto ou chame o administrador (seção 3.4). |
| "Sangria maior que o dinheiro em caixa" | O valor passa do dinheiro que deveria estar na gaveta. Confira o valor. |
| Sem resposta do servidor ou falha de rede | Espere um pouco e tente de novo. Se estava finalizando uma venda, **não** comece outra: abra **Vendas** e veja se ela foi gravada. Finalizar de novo a mesma venda na tela não duplica. |
| O sistema pediu a senha no meio da venda | Passou o tempo sem uso. Entre de novo com o mesmo usuário: a venda continua na tela. |
| "Usuário ou senha inválidos" ou login bloqueado | Confira o teclado (Caps Lock). Depois de 5 erros, espere 15 minutos ou peça ao administrador uma senha nova. |
| O comprovante não sai na impressora | Na janela de impressão, confira se a impressora térmica está escolhida. Persistindo, avise o responsável. |

Qualquer outra mensagem: anote o texto exato, o horário e o que estava fazendo, e avise o responsável.

---

## 9. Importar produtos por planilha (ADMIN e ESTOQUE)

Para cadastrar muitos produtos de uma vez (por exemplo, na implantação).

1. Abra **Produtos** e clique em **Importar planilha**.
2. Clique em **Baixar modelo** e abra o arquivo no Excel. Uma linha por produto:
   - obrigatórios: **sku**, **nome** e **preco_venda**;
   - opcionais: **codigo_barras**, **preco_custo**, **estoque_inicial**, **estoque_minimo**, **unidade** (UN, CX, PCT, KG, G, M ou L; vazio = UN) e **descricao**.
   - Valores como no Excel: `12,50` ou `1.234,56`. O ponto separa milhar: `1.000` é mil.
3. Antes de digitar os códigos de barras, selecione a coluna **codigo_barras** e formate como **Texto**. Sem isso o Excel apaga os zeros à esquerda ou mostra `7,89E+12`.
4. Salve como **CSV** ("CSV (separado por vírgulas)" ou "CSV UTF-8").
5. Na tela, escolha o arquivo e clique em **Conferir**. Nada é gravado nesta etapa: aparecem os produtos lidos ou a lista de linhas com problema (o número da linha é o mesmo do Excel).
6. Sem erros, clique em **Importar**.

- É tudo ou nada: se uma linha tiver erro, nenhum produto entra.
- A importação só cria produtos novos. SKU já cadastrado aparece como erro; para mudar preço ou dados de um produto existente, use **Editar** na tela de produtos.
- O **estoque_inicial** entra como uma entrada no histórico do produto (observação "Importação de planilha"), ao preço de custo.
- Limite: 5.000 produtos e 2 MB por arquivo. Colunas que o sistema não conhece são ignoradas e listadas na conferência.
