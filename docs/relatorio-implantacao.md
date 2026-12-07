# Relatório de implantação

**Sistema de estoque, ordens de serviço e PDV** · versão de dezembro de 2026

Este relatório reúne o que é preciso decidir, preparar e fazer para pôr o sistema em uso na loja: o que ele faz e o que não faz, que servidor e equipamentos usar, quem acessa o quê, como proteger os dados e como voltar atrás se algo der errado. Os comandos de instalação estão no `docs/guia-implantacao.md`; o uso no balcão, no `docs/manual-operador.md`; os testes de aceite, no `docs/checklist-homologacao.md`.

## 1. Situação do sistema

- Todas as funções combinadas no escopo do PDV estão prontas: venda de balcão com leitor, descontos, pagamento misto, caixa com sangria, suprimento e fechamento conferido, cancelamento e devolução, cadastro de clientes, perfil CAIXA, relatórios com exportação para Excel e comprovante em impressora térmica. Ordens de serviço, cadastro de usuários, trilha de auditoria e importação de produtos por planilha também funcionam pela tela.
- Os 7 cenários de aceite do escopo passam em teste automático, que roda a cada versão junto com os demais (404 testes no servidor e 228 na interface, sem falhas). A mesma bateria roda também num PostgreSQL igual ao da produção.
- Uma auditoria de código e segurança levantou 65 pontos ao longo do projeto. Todos foram resolvidos; os detalhes, com a prova de cada um, estão em `AUDITORIA.md`.
- Falta a homologação na loja: testar com os equipamentos e os operadores reais e assinar o checklist.

## 2. O que o sistema faz e o que não faz

| Faz | Não faz (fora do escopo) |
|---|---|
| Registra vendas, baixa o estoque e controla o caixa | **Não emite nota fiscal** (NF-e, NFC-e, NFS-e). O comprovante diz que não tem valor fiscal |
| Aceita dinheiro (com troco), PIX, débito e crédito, também misturados | Não se liga à maquininha (TEF) nem confere o PIX no banco: o operador informa a forma |
| Imprime o comprovante pela impressão do navegador | Não imprime direto na impressora (ESC/POS), sem a janela do navegador |
| Funciona com vários caixas ao mesmo tempo na mesma loja | Não opera várias lojas, loja virtual nem aplicativo de celular |
| Ordens de serviço com baixa das peças na finalização | Não faz venda a prazo (fiado), contas a receber nem orçamentos |
| Funciona pela rede, com o servidor ligado | **Não funciona sem conexão com o servidor** (sem modo offline) |

**Nota fiscal:** a loja continua emitindo a nota pelo meio que já usa. O contador precisa confirmar como as duas rotinas convivem no balcão. Essa responsabilidade deve constar no contrato.

## 3. Decisões a tomar com a loja antes de instalar

| Assunto | Pergunta | Hoje no sistema |
|---|---|---|
| Servidor | Domínio na internet ou só rede local? Linux ou Windows? (seção 4) | os dois modos estão prontos |
| Terminais | Quantos caixas funcionam ao mesmo tempo? Quantos operadores? | sem limite; cada operador tem o próprio caixa |
| Desconto | Qual o limite sem o administrador, por perfil? | 10% do valor da venda para CAIXA e para VENDAS (provisório) |
| Formas de pagamento | Dinheiro, PIX, débito e crédito bastam? | só essas quatro |
| Cupom | O cupom deve trazer nome, CNPJ, endereço e telefone da loja? | **hoje não traz**: mostra "Comprovante de venda", o número, o operador e o cliente. Incluir os dados da loja é um ajuste pequeno, a combinar |
| Cliente | Identificar o cliente em toda venda ou só quando ele pedir? | opcional |
| Impressora e leitor | Modelos que a loja tem ou vai comprar | qualquer impressora térmica de 80 mm com driver para Windows; qualquer leitor USB que funcione como teclado |
| Internet | A conexão do balcão é estável? O que fazer se cair? (seção 9) | sem modo offline |
| Nota fiscal | Como a loja emite hoje? O contador aprovou? | fora do sistema |
| Fuso | A loja fica fora do horário de Brasília? | Brasília; ajustável |
| Produtos | Quem prepara a lista de produtos (código de barras, preço, estoque inicial)? | cadastro pela tela ou importação de planilha CSV (manual do operador, seção 9) |

## 4. Servidor: escolha do modo

| | **A. Domínio na internet** | **B. Rede local da loja** |
|---|---|---|
| Onde fica | servidor Linux alugado (VPS) ou na loja com IP público | um computador na loja, Linux ou Windows |
| Endereço | `https://pdv.minhaloja.com.br` | `https://192.168.0.10` (ou um nome) |
| Acesso de fora da loja | sim (o dono vê relatórios de casa) | não |
| Se a internet cair | o balcão para, se o servidor for alugado | o balcão continua |
| Certificado HTTPS | automático (Let's Encrypt) | do próprio sistema; instalado uma vez em cada terminal |
| Custo mensal | aluguel do servidor e do domínio | nenhum, mas o computador precisa ficar ligado e protegido |
| Cuidados | portas 80 e 443 abertas na internet | IP fixo no roteador; no Windows, o Docker Desktop exige um usuário logado (ver o guia) |

**Recomendação:** se a internet da loja não for confiável, modo B, com o servidor na loja e a cópia do backup indo para a nuvem quando a internet estiver no ar. Se o dono quiser ver relatórios de fora e a internet for boa, modo A.

**Servidor (qualquer modo):** 4 GB de RAM, 10 GB de disco livres mais o espaço dos backups, Docker instalado. Ligado o tempo todo, de preferência com nobreak.

**Terminais:** computador com Chrome ou Edge atualizado, tela de 1366 × 768 ou maior, na mesma rede do servidor (modo B) ou com internet (modo A). Em cada caixa: impressora térmica de 80 mm e leitor de código de barras USB.

## 5. Instalação e primeiro acesso (resumo)

O passo a passo com os comandos está em `docs/guia-implantacao.md`. Em resumo:

1. Instalar o Docker no servidor e baixar o sistema.
2. Preencher o arquivo de configuração (`.env`): senhas do banco, senha inicial do administrador, endereço e modo do HTTPS.
3. Subir o sistema com um comando e conferir que os três serviços ficaram saudáveis.
4. No modo B, instalar o certificado em cada terminal.
5. Entrar como `admin`, **trocar a senha**, apagar a senha inicial do arquivo de configuração.
6. Cadastrar os usuários da loja (seção 6) e os produtos (um a um ou importando a planilha).
7. Configurar impressora e leitor em cada caixa e imprimir um cupom de teste.
8. Agendar o backup diário e a cópia para fora do servidor (seção 7), e testar uma restauração.
9. Fazer o checklist de homologação com a loja.

## 6. Usuários e perfis

Um usuário por pessoa, nunca compartilhado: a auditoria registra quem fez cada cancelamento, desconto acima do limite, mudança de preço e alteração de cadastro.

| Perfil | Para quem | Pode | Não pode |
|---|---|---|---|
| **ADMIN** | dono ou gerente (1 ou 2 pessoas) | tudo: usuários, auditoria, cancelar e devolver venda, mudar preço, desconto acima do limite, ver CPF/CNPJ inteiro | — |
| **VENDAS** | vendedor ou atendente que também abre OS | vender, o próprio caixa, ver todos os caixas e vendas, ordens de serviço, cadastrar e alterar clientes, relatórios de vendas | cancelar venda, mudar preço, ver custo, usuários |
| **CAIXA** | operador de caixa | vender, o próprio caixa e as próprias vendas, cadastrar cliente, relatórios só dos próprios números | cancelar venda, mudar preço, ver custo, ordens de serviço, cadastro de produtos |
| **ESTOQUE** | quem recebe mercadoria e cuida do cadastro | produtos, preço de custo, entradas e saídas de estoque, consultar e finalizar OS, relatórios de estoque | vender, ver clientes e vendas |

Regras de senha: 10 caracteres ou mais, com letra minúscula, maiúscula e número, sem conter o login. Depois de 5 senhas erradas, o login fica bloqueado por 15 minutos. A sessão termina depois de 30 minutos sem uso ou 12 horas depois de entrar.

Preencher antes da instalação:

| Nome | Login | Perfil | Terminal |
|---|---|---|---|
| | | | |
| | | | |
| | | | |

## 7. Backup e restauração

- **Backup diário automático** de madrugada, guardado por 14 dias no servidor. Pode rodar com a loja aberta.
- **Cópia fora do servidor todo dia** (outro computador, disco externo ou nuvem). Sem ela, um defeito no disco ou um roubo do servidor leva junto os dados e os backups.
- **Teste de restauração** na instalação e depois a cada três meses, num ambiente de teste. Um backup só vale se restaura.
- Guardar uma cópia do arquivo de configuração (`.env`) num lugar seguro, separado do backup.

O que o backup leva: todos os dados (produtos, estoque, vendas, caixas, clientes, ordens de serviço, usuários, auditoria). O que se perde numa restauração: o que foi feito depois do horário do backup.

## 8. Treinamento e entrada em produção

1. **Treinamento** (cerca de 1 hora por turma): operadores com o `manual-operador.md` na mão, em vendas de teste; ADMIN também com cancelamento, devolução, fechamento de caixa de outro operador, usuários e relatórios.
2. **Homologação:** o checklist completo com os equipamentos reais, incluindo um operador fazendo 10 vendas sem ajuda e um fechamento conferido com a gaveta.
3. **Dados reais:** cadastro final dos produtos com estoque inicial (pela planilha ou por entrada de estoque) e apagar o que foi feito nos testes (instalar de novo com banco limpo ou combinar o que fica).
4. **Primeiro dia:** acompanhamento no balcão na abertura e no fechamento do caixa.
5. **Primeira semana:** conferir todo dia o fechamento de cada caixa e o relatório de vendas, e anotar dúvidas e problemas.

## 9. Riscos conhecidos

| Risco | Impacto | O que fazer |
|---|---|---|
| Venda registrada sem nota fiscal emitida por fora | problema fiscal para a loja | validar a rotina com o contador; constar no contrato |
| Internet ou servidor fora do ar | balcão parado (o sistema não opera offline) | modo B se a internet for instável; procedimento de contingência: anotar as vendas em papel com forma de pagamento e lançar quando voltar |
| Servidor Windows desligado, suspenso ou sem usuário logado | balcão parado | nobreak, suspensão desligada, login automático (ver o guia) |
| Disco do servidor perdido | perda dos dados desde a última cópia externa | cópia externa diária e teste de restauração |
| Cadastro de produtos incompleto (sem código de barras, preço errado) | venda lenta e erros no caixa | revisar a carga de produtos antes de entrar em produção |
| Impressora com margens ou papel diferentes | cupom cortado ou em várias tiras | configurar e testar no terminal real (guia, seção "Impressora") |
| Senha compartilhada entre operadores | auditoria sem valor, fechamento sem responsável | um usuário por pessoa; desativar quem sai da loja |
| Limite de desconto provisório (10%) | desconto fora da política da loja | definir o limite com a loja antes de começar (seção 3) |

## 10. Plano de volta

Se uma atualização ou uma operação der errado:

1. **Parar e registrar:** anotar o horário, o que aconteceu e a mensagem.
2. **Voltar a versão** do sistema para a anterior (o guia mostra o comando) e subir de novo.
3. **Restaurar o backup** mais recente anterior ao problema, se os dados foram afetados. O próprio processo guarda antes uma cópia do estado atual, para desfazer a restauração se preciso.
4. **Conferir:** login, estoque de alguns produtos, últimas vendas e caixa aberto.
5. **Lançar de novo** o que foi feito entre o backup e o problema (vendas anotadas em papel, entradas de estoque).

Antes de qualquer atualização, o responsável técnico faz um backup e atualiza fora do horário da loja.

## 11. Contatos

| Papel | Nome | Telefone | E-mail |
|---|---|---|---|
| Responsável pela loja | | | |
| Administrador do sistema na loja | | | |
| Responsável técnico | | | |
| Contador | | | |

## Aprovação

| | Nome | Assinatura | Data |
|---|---|---|---|
| Pela loja | | | |
| Responsável técnico | | | |
