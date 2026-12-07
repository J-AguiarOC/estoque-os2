# Guia de Implantação

Como instalar, atualizar, fazer backup e restaurar o sistema (estoque, ordens de serviço e PDV) num servidor com Docker, e como preparar os terminais do balcão (navegador, impressora e leitor).

## O que sobe

Um único comando, `docker compose up -d --build`, sobe três serviços:

| Serviço | O que é | Porta |
|---|---|---|
| `proxy` | Caddy: HTTPS, a interface web (React, compilada dentro da imagem) e o repasse da API | 80 e 443, as únicas abertas |
| `app` | API Spring Boot (Java 25). Aplica as migrações do banco (Flyway) ao subir | 8080, só na rede interna |
| `db` | PostgreSQL 16 | nenhuma (rede interna); manutenção com `docker compose exec db psql -U <DB_USER> estoque` |

Os serviços sobem em ordem e cada um espera o anterior ficar saudável: banco, depois API, depois proxy. Os containers rodam com o disco só de leitura (onde dá), sem capacidades extras do Linux e com limite de memória (banco 1 GB, API 1 GB, proxy 256 MB).

No proxy, `/api`, `/actuator` e `/swagger-ui*` vão para a API. Todo o resto é a interface: uma rota como `/venda` aberta direto (ou com F5) recebe o `index.html`, e o React mostra a tela. O Swagger fica desligado em produção (só existe no modo de desenvolvimento).

| Arquivo | Papel |
|---|---|
| `docker-compose.yml` | os três serviços, volumes e ordem de subida |
| `Dockerfile` | imagem da API (Maven compila, roda num JRE Alpine com usuário sem privilégio) |
| `Dockerfile.proxy` | imagem do proxy (Node compila `frontend/`, o resultado vai para o Caddy em `/srv`) |
| `Caddyfile` | rotas, cache e cabeçalhos de segurança (vai dentro da imagem do proxy) |
| `docker/postgres/` | cria o usuário da aplicação no banco na primeira subida |
| `.env` | senhas, endereço e opções (não vai para o Git) |
| `scripts/backup.sh` · `scripts/restaurar.sh` · `scripts/usuario-app.sh` | backup, restauração e permissões do usuário da aplicação |

O banco tem **dois usuários**. O **dono** (`DB_USER`) cria e altera as tabelas (migrações) e faz backup e restauração. O **usuário da aplicação** (`DB_APP_USER`) só lê e grava dados: se alguém achar uma falha na API, não consegue apagar tabelas.

## Escolha o modo de instalação

| | **A. Domínio na internet** | **B. Rede local da loja** |
|---|---|---|
| Servidor | Linux (VPS ou máquina na loja com IP público) | Computador da loja, Linux ou Windows com Docker Desktop |
| Acesso | de qualquer lugar, por `https://pdv.minhaloja.com.br` | só dentro da loja, por `https://192.168.0.10` ou `https://servidor-pdv` |
| Certificado | Let's Encrypt, automático e reconhecido por todo navegador | do próprio Caddy: é preciso instalar a autoridade dele em cada terminal (uma vez) |
| `.env` | `DOMAIN=pdv.minhaloja.com.br`, `CADDY_TLS=seu-email@loja.com.br`, `HSTS_MAX_AGE=31536000` (depois de conferir o certificado) | `DOMAIN=192.168.0.10` (ou o nome), `CADDY_TLS=internal`, `HSTS_MAX_AGE=0` |
| Precisa de | registro DNS tipo A apontando para o servidor e portas 80 e 443 abertas na internet | IP fixo para o servidor (reserva no roteador) e porta 443 liberada no firewall da rede local |
| Internet caiu | o balcão para (a não ser que o servidor esteja na loja e os terminais o acessem pela rede local) | o balcão continua; só o backup para fora do servidor espera a internet voltar |

## Requisitos do servidor

- Docker Engine com o plugin Compose (`docker compose version`) no Linux, ou Docker Desktop (com WSL 2) no Windows.
- 4 GB de RAM (os containers usam até cerca de 2,3 GB) e 10 GB de disco livres, mais o espaço dos backups.
- `git`, `bash` e `gzip` para os scripts (no Windows, o Git for Windows traz o Git Bash).
- Relógio do servidor certo (sincronizado pela internet ou pelo roteador).

**Servidor Windows (modo B):** o Docker Desktop só roda com um usuário logado. Configure o Windows para entrar sozinho nesse usuário, marque "Start Docker Desktop when you sign in" nas configurações do Docker Desktop, desligue a suspensão e a hibernação e libere a porta 443 (TCP) de entrada no Firewall do Windows para a rede privada. Os containers voltam sozinhos depois de reiniciar (`restart: unless-stopped`). Este modo foi testado no Docker Desktop do desenvolvimento, não num servidor de loja: faça o checklist de homologação no servidor definitivo.

Ensaio de 2026-12-07 (Windows 11, Docker Desktop 29.9, `git clone` do GitHub numa pasta nova, `DOMAIN` com o IP da rede): subida em 50 s com o cache de build, HTTPS pelo IP com o certificado do Caddy, troca da senha do admin, dados de demonstração, venda com pagamento misto e reenvio idempotente, comprovante, backup e restauração (21 s) pelo Git Bash. O ensaio achou um defeito, já corrigido no `Caddyfile`: acessando por IP, o navegador não manda o nome do site no TLS e o Caddy recusava a conexão (`default_sni`). No Windows, o backup fica legível por outros usuários da máquina (o `umask 077` não vale no NTFS): use uma pasta só do usuário do servidor.

## Primeira instalação

1. Baixe o código no servidor:
   ```bash
   git clone <url-do-repositorio> /opt/estoque && cd /opt/estoque
   ```
2. Crie o `.env` a partir do modelo e preencha:
   ```bash
   cp .env.example .env
   chmod 600 .env
   openssl rand -base64 24     # gera uma senha forte; rode de novo para cada senha
   ```
   | Variável | O que pôr |
   |---|---|
   | `DB_USER` / `DB_PASSWORD` | dono do banco (ex.: `estoque_dono`) e uma senha gerada |
   | `DB_APP_USER` / `DB_APP_PASSWORD` | usuário da aplicação (ex.: `estoque_app`), **diferente** do dono, e outra senha gerada |
   | `ADMIN_PASSWORD` | senha inicial do usuário `admin`, com 8 caracteres ou mais. Só é usada na primeira subida, quando ainda não existe nenhum usuário |
   | `DOMAIN` | o endereço do sistema: domínio (modo A), IP ou nome do servidor na rede (modo B); `localhost` só para teste |
   | `CADDY_TLS` | `internal` (modo B e teste) ou o seu e-mail (modo A, para a Let's Encrypt) |
   | `HSTS_MAX_AGE` | `0` no modo B e no teste; `31536000` no modo A, só depois de conferir que o certificado está válido |
   | `APP_FUSO` | opcional: fuso da loja, se não for o de Brasília (ex.: `America/Manaus`). O dia do caixa e dos relatórios usa esse fuso |

   Valores com espaço, aspas, `$` ou `;` funcionam: o `.env` é lido pelo compose, nunca executado. Sem uma variável obrigatória, o compose se recusa a subir e diz qual falta.
3. Suba tudo:
   ```bash
   docker compose up -d --build
   ```
   A primeira vez leva alguns minutos, porque baixa as imagens e compila a API e a interface (no teste de 2026-12-02, 5,5 min). As próximas usam o cache.
4. Confira:
   ```bash
   docker compose ps        # os três "healthy"
   docker compose logs app | grep -E "Successfully applied|Started|Administrador"
   ```
5. Modo B: instale a autoridade do Caddy nos terminais (seção [Terminais](#terminais-do-balcão)).
6. Abra `https://SEU-ENDERECO` e entre com `admin` e a senha do `ADMIN_PASSWORD`.
7. **Troque a senha do admin:** menu **Usuários** → linha do `admin` → **Senha**. A nova precisa de 10 ou mais caracteres, com minúscula, maiúscula e número, e não pode conter o login.
8. **Apague o valor de `ADMIN_PASSWORD` no `.env`** e rode `docker compose up -d`. Enquanto ele ficar no ambiente, a API avisa no log a cada subida.
9. Em **Usuários** → **Novo usuário**, cadastre os usuários da loja, um por pessoa, com o perfil certo (ver o relatório de implantação). Passe a senha inicial pessoalmente.
10. Agende o backup e a cópia para fora do servidor (abaixo).

### Instalação feita antes do usuário da aplicação

Quem instalou antes de dezembro de 2026 tem só o `DB_USER` no `.env`, e a aplicação usava o dono do banco. Para separar:
```bash
BACKUP_DIR=/backup ./scripts/backup.sh     # sempre antes
# acrescente ao .env: DB_APP_USER (diferente do DB_USER) e DB_APP_PASSWORD
git pull
docker compose up -d db                    # o banco sobe com as variáveis novas
./scripts/usuario-app.sh                   # cria o usuário da aplicação e as permissões (pode repetir)
docker compose up -d --build
```

### Teste local com `localhost`

Com `DOMAIN=localhost` e `CADDY_TLS=internal`, o navegador mostra um aviso de certificado até a autoridade do Caddy ser instalada (mesmo passo dos terminais, abaixo). Com `curl`, use `--cacert caddy-root.crt` (no Windows, acrescente `--ssl-no-revoke`).

## Terminais do balcão

### Navegador

Chrome ou Edge atualizados, tela de 1366 × 768 ou maior. Crie um atalho na área de trabalho para `https://SEU-ENDERECO/venda`.

### Certificado no modo B (rede local)

Uma vez, no servidor:
```bash
docker compose cp proxy:/data/caddy/pki/authorities/local/root.crt caddy-root.crt
```
Em cada terminal Windows: copie o `caddy-root.crt`, clique duas vezes nele → **Instalar Certificado** → **Máquina Local** → **Colocar todos os certificados no repositório a seguir** → **Autoridades de Certificação Raiz Confiáveis** → **Concluir**. Feche e abra o navegador. O cadeado aparece sem aviso.

A autoridade fica no volume `caddy_data`: **não apague esse volume**, senão é preciso instalar a nova em todos os terminais.

### Impressora térmica (80 mm)

O comprovante é uma página HTML do tamanho do cupom, impressa pela janela de impressão do navegador. Não há driver especial.

1. Instale o driver do fabricante no terminal e imprima a página de teste do Windows.
2. No sistema, faça uma venda de teste e tecle Enter no aviso "Venda concluída". Na janela de impressão do navegador, escolha a impressora térmica e, em **Mais definições**: **Margens: Nenhuma**, **Escala: Padrão (100%)**, **Cabeçalhos e rodapés: desmarcado**. O navegador guarda essas escolhas.
3. Confira: o cupom sai numa tira só, sem corte no meio, com "SEM VALOR FISCAL" no topo e no rodapé.

Opcional, para imprimir sem a janela (o cupom vai direto para a impressora padrão do Windows): abra o navegador com `--kiosk-printing` no atalho. Teste antes no terminal da loja.

### Leitor de código de barras

Leitor USB que funciona como teclado (padrão de fábrica da maioria). Ele precisa mandar **Enter** depois do código: abra o Bloco de Notas, leia um produto e veja se o cursor desce uma linha. Se não descer (ou se ele mandar Tab), configure o sufixo Enter (CR) pelo manual do leitor, lendo o código de configuração.

## Atualizar para uma versão nova

```bash
cd /opt/estoque
BACKUP_DIR=/backup ./scripts/backup.sh     # sempre antes
git pull
docker compose up -d --build
docker compose ps                          # os três "healthy"
```
- As migrações novas do banco rodam sozinhas quando a API sobe. Se uma falhar, a API não sobe, e o log mostra o motivo (`docker compose logs app`). Nesse caso, restaure o backup feito antes (abaixo) e volte o código (`git checkout <versão anterior>`).
- Leia em `PROGRESSO.md` os avisos "Antes do deploy" da versão. Algumas migrações travam tabelas por alguns segundos: atualize fora do horário da loja.
- Durante a troca, a API fica fora do ar por uns 30 segundos (o proxy responde 502 nesse intervalo).
- Mudou só o `Caddyfile`? Ele está dentro da imagem do proxy: `docker compose up -d --build proxy`.

## Backup

`scripts/backup.sh` grava um `pg_dump` compactado do banco em `BACKUP_DIR` (padrão `/backup`), com data e hora no nome (`estoque_2026-12-02_030000.sql.gz`), e apaga os backups com mais de 14 dias.
- O dump vai primeiro para um arquivo temporário, e só é renomeado se o `pg_dump` terminou e o gzip está íntegro. Um backup que falhou no meio nunca fica com nome de backup bom.
- Pode rodar com o sistema em uso: o `pg_dump` lê um retrato consistente do banco sem parar as vendas.
- Os arquivos são criados só com permissão do dono (`umask 077`).

Agende no cron do servidor Linux (todo dia às 3h):
```bash
crontab -e
0 3 * * * cd /opt/estoque && BACKUP_DIR=/backup ./scripts/backup.sh >> /var/log/estoque-backup.log 2>&1
```
No Windows, use o **Agendador de Tarefas**: ação "Iniciar um programa", programa `C:\Program Files\Git\bin\bash.exe`, argumentos `-c "cd /c/estoque && BACKUP_DIR=/c/backup ./scripts/backup.sh >> /c/backup/backup.log 2>&1"` (ajuste as pastas), todo dia às 3h, "executar estando o usuário conectado ou não" desmarcado (o Docker Desktop precisa do usuário logado).

**Copie os backups para fora do servidor** (outro computador, disco externo ou nuvem). Um backup no mesmo disco do banco não protege contra a perda do disco ou do servidor. Exemplo com `rsync` para outra máquina:
```bash
30 3 * * * rsync -a /backup/ usuario@outra-maquina:/backups/estoque/
```
No Windows, uma pasta sincronizada com a nuvem (OneDrive, Google Drive) como `BACKUP_DIR` resolve a cópia externa.

Os volumes `caddy_data` (certificados e, no modo B, a autoridade instalada nos terminais) e os arquivos `.env` e `Caddyfile` não estão no dump. Guarde uma cópia do `.env` num lugar seguro: sem ele, o backup restaura, mas é preciso redefinir as senhas.

## Restauração

```bash
./scripts/restaurar.sh /backup/estoque_2026-12-02_030000.sql.gz
```
O script **apaga o banco atual** e põe no lugar o do arquivo. Por isso pede para digitar `RESTAURAR` (ou `CONFIRMAR=sim`, para rodar sem perguntar). Antes de tudo, confere se o arquivo existe e se o gzip está íntegro (senão, para sem mexer em nada) e trabalha numa cópia dele. Depois:
1. faz um backup do estado atual em `BACKUP_DIR` (para desfazer a restauração, se preciso);
2. para a API (ninguém grava durante a restauração);
3. apaga e recria o banco `estoque`;
4. carrega o arquivo numa transação só: ou entra inteiro, ou nada;
5. confere o usuário da aplicação e as permissões dele (`usuario-app.sh`; o backup pode ser de antes dele);
6. sobe a API e espera ela ficar saudável.

Se algo falhar depois do passo 1, o script mostra o arquivo do backup de segurança e o comando para voltar a ele.

Todos os dados voltam ao momento do backup, inclusive a numeração das vendas (a próxima venda continua a sequência do backup, sem lacuna) e os usuários com as senhas daquela data. O que foi gravado depois do backup se perde (mas fica no backup de segurança do passo 1).

**Teste a restauração de tempos em tempos**, num ambiente de teste (abaixo), com o backup mais recente. Um backup só vale se restaura.

### Testado em 2026-12-07 (versão atual, com o usuário da aplicação separado)

Num banco de teste (projeto `estoque-teste`, PostgreSQL 16.16, banco novo até a V16):
1. O usuário da aplicação não é superusuário e não consegue criar nem apagar tabelas.
2. Backup com `scripts/backup.sh`: 1,3 s, 8 KB.
3. Um produto criado depois do backup sumiu com a restauração. Um criado antes dele continuou lá.
4. `scripts/restaurar.sh`, com os 6 passos, levou 20 s, incluindo parar e subir a API.
5. Depois da restauração, a API conseguiu criar um produto. Ou seja, o passo 5 refez as permissões do usuário da aplicação.

### Testado em 2026-12-02 (versão anterior do script, sem os passos 4 em transação e 5)

Num banco de teste (projeto `estoque-teste`, PostgreSQL 16.16), com dados criados pela API: 6 produtos, 2 vendas (uma com pagamento misto e troco), 1 devolução e o caixa aberto.
1. Backup gerado com `scripts/backup.sh` (8 KB).
2. Depois do backup, foram feitas mais uma venda, um produto novo e uma sangria.
3. `scripts/restaurar.sh` levou 1 min 33 s, incluindo parar e subir a API.
4. O dump de dados depois da restauração ficou **idêntico, byte a byte**, ao de antes do backup.
5. A API voltou a funcionar: o login funcionou, o produto criado depois do backup não existe mais, os saldos voltaram e a venda seguinte recebeu o nº 3, sem lacuna.
6. O backup de segurança (passo 1 do script) guardou o estado com as mudanças.
7. O script recusou, sem mexer no banco, uma confirmação errada, um arquivo inexistente e um arquivo corrompido.

## Ambiente de teste ao lado

Para testar uma versão ou uma restauração sem tocar no banco de produção, use outro nome de projeto e outro `.env`. Os volumes ficam separados (`estoque-teste_pgdata`):
```bash
cp .env.example .env.teste        # preencha com senhas de teste
export COMPOSE_PROJECT_NAME=estoque-teste ENV_FILE=.env.teste
docker compose --env-file .env.teste up -d --build
BACKUP_DIR=/tmp/bk-teste ./scripts/backup.sh
CONFIRMAR=sim ./scripts/restaurar.sh /tmp/bk-teste/estoque_....sql.gz
docker compose --env-file .env.teste down -v   # apaga o ambiente de teste e os dados dele
```
As portas 80 e 443 são as mesmas da produção: no mesmo servidor, pare a produção antes (`docker compose stop` sem o `COMPOSE_PROJECT_NAME`) ou teste em outra máquina. **Nunca rode `down -v` sem o `COMPOSE_PROJECT_NAME` de teste**: o `-v` apaga o volume do banco.

## Problemas comuns

| Sintoma | Causa provável e o que fazer |
|---|---|
| `Defina DB_USER no arquivo .env` (ou outra variável) | `.env` ausente ou incompleto (passo 2). |
| `502 Bad Gateway` | A API está subindo ou caiu. `docker compose ps` e `docker compose logs app`. |
| A API não fica "healthy" | Veja `docker compose logs app`: senha do banco errada (o volume guarda as senhas da primeira subida; mudar `DB_PASSWORD` ou `DB_APP_PASSWORD` depois exige mudar também no PostgreSQL, e para o usuário da aplicação basta rodar `scripts/usuario-app.sh`) ou migração com erro. |
| Log: "ADMIN_PASSWORD continua definido" | Apague o valor no `.env` e rode `docker compose up -d` (passo 8). |
| Aviso de certificado no navegador (modo B) | A autoridade do Caddy não foi instalada nesse terminal, ou o volume `caddy_data` foi apagado. Ver [Terminais](#terminais-do-balcão). |
| Certificado não emitido (modo A) | DNS ainda não aponta para o servidor, ou a porta 80/443 está fechada. `docker compose logs proxy`. |
| O navegador recusa abrir o sistema por HTTP ou com certificado diferente | `HSTS_MAX_AGE` foi ligado antes de o certificado estar certo. Corrija o certificado; o navegador volta a aceitar quando o prazo vencer ou limpando o HSTS do site nas configurações dele. |
| `port is already allocated` | Outro programa (ou outro projeto do compose) usa a 80 ou a 443. |
| Dia do caixa ou dos relatórios errado perto da meia-noite | Fuso da loja diferente de Brasília: defina `APP_FUSO` no `.env` e `docker compose up -d`. |
| A tela não mudou depois de atualizar | O `index.html` não fica em cache; recarregue a página (Ctrl+F5) e confira se o `--build` rodou. |

Logs: `docker compose logs -f app` (API), `proxy` (acessos e certificados), `db`.
