# Guia de Implantação

Como instalar, atualizar, fazer backup e restaurar o sistema (estoque, ordens de serviço e PDV) num servidor com Docker.

## O que sobe

Um único comando, `docker compose up -d --build`, sobe três serviços:

| Serviço | O que é | Porta |
|---|---|---|
| `proxy` | Caddy: HTTPS automático, a interface web (React, compilada dentro da imagem) e o repasse da API | 80 e 443, as únicas abertas |
| `app` | API Spring Boot (Java 25). Aplica as migrações do banco (Flyway) ao subir | 8080, só na rede interna |
| `db` | PostgreSQL 16 | nenhuma (rede interna); manutenção com `docker compose exec db psql -U $DB_USER estoque` |

Os serviços sobem em ordem e cada um espera o anterior ficar saudável: banco, depois API, depois proxy.

No proxy, `/api/*`, `/actuator/health`, `/swagger-ui*` e `/v3/api-docs*` vão para a API. Todo o resto é a interface: uma rota como `/venda` aberta direto (ou com F5) recebe o `index.html`, e o React mostra a tela.

| Arquivo | Papel |
|---|---|
| `docker-compose.yml` | os três serviços, volumes e ordem de subida |
| `Dockerfile` | imagem da API (Maven compila, roda num JRE Alpine com usuário sem privilégio) |
| `Dockerfile.proxy` | imagem do proxy (Node compila `frontend/`, o resultado vai para o Caddy em `/srv`) |
| `Caddyfile` | rotas, cache e cabeçalhos de segurança (vai dentro da imagem do proxy) |
| `.env` | senhas e domínio (não vai para o Git) |
| `scripts/backup.sh` · `scripts/restaurar.sh` | backup e restauração do banco |

## Requisitos do servidor

- Linux com Docker Engine e o plugin Compose (`docker compose version`). Também roda no Docker Desktop (Windows/Mac), para teste.
- 2 GB de RAM livres e 5 GB de disco, mais o espaço dos backups.
- Portas 80 e 443 liberadas no firewall e no roteador. Sem a 80, o certificado não é emitido.
- Um domínio (ex.: `pdv.minhaloja.com.br`) com registro DNS do tipo A apontando para o IP do servidor, **antes** da primeira subida.
- `git`, `bash` e `gzip` (para os scripts de backup).

## Primeira instalação

1. Baixe o código no servidor:
   ```bash
   git clone <url-do-repositorio> /opt/estoque && cd /opt/estoque
   ```
2. Crie o `.env` a partir do modelo e preencha:
   ```bash
   cp .env.example .env
   chmod 600 .env
   openssl rand -base64 24     # gera uma senha forte; use uma para DB_PASSWORD
   ```
   | Variável | O que pôr |
   |---|---|
   | `DB_USER` | usuário do banco (ex.: `estoque_app`) |
   | `DB_PASSWORD` | senha gerada acima |
   | `ADMIN_PASSWORD` | senha inicial do usuário `admin`, com 8 caracteres ou mais. Só é usada na primeira subida, quando ainda não existe nenhum usuário |
   | `DOMAIN` | **obrigatório**: o domínio do sistema (ex.: `pdv.minhaloja.com.br`). `localhost` só para teste |

   Sem `DB_USER` ou `DB_PASSWORD`, o compose se recusa a subir e diz qual falta.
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
5. Abra `https://SEU-DOMINIO` e entre com `admin` e a senha do `ADMIN_PASSWORD`.
6. **Troque a senha do admin** (a nova segue a política forte: 10 ou mais caracteres, com minúscula, maiúscula e número):
   ```bash
   curl -u admin -X PUT https://SEU-DOMINIO/api/usuarios/1/senha \
     -H 'Content-Type: application/json' -d '{"senha":"NovaSenhaForte2027"}'
   ```
   Depois, apague `ADMIN_PASSWORD` do `.env` (ele não é mais lido).
7. Cadastre os usuários da loja (`POST /api/usuarios`, ou pelo Swagger em `https://SEU-DOMINIO/swagger-ui.html`) e agende o backup (abaixo).

### Teste local com `localhost`

Com `DOMAIN=localhost`, o Caddy usa um certificado da própria autoridade interna, e o navegador mostra um aviso. Para não ver o aviso, confie no certificado raiz dele:
```bash
docker compose cp proxy:/data/caddy/pki/authorities/local/root.crt caddy-root.crt
```
Importe `caddy-root.crt` como autoridade confiável no sistema ou no navegador. Com `curl`, use `--cacert caddy-root.crt` (no Windows, acrescente `--ssl-no-revoke`).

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

Agende no cron do servidor (todo dia às 3h):
```bash
crontab -e
0 3 * * * cd /opt/estoque && BACKUP_DIR=/backup ./scripts/backup.sh >> /var/log/estoque-backup.log 2>&1
```

**Copie os backups para fora do servidor** (outro computador, disco externo ou nuvem). Um backup no mesmo disco do banco não protege contra a perda do disco ou do servidor. Exemplo com `rsync` para outra máquina:
```bash
30 3 * * * rsync -a /backup/ usuario@outra-maquina:/backups/estoque/
```

Os volumes `caddy_data` (certificados) e os arquivos `.env` e `Caddyfile` não estão no dump. Guarde uma cópia do `.env` num lugar seguro: sem ele, o backup restaura, mas é preciso redefinir as senhas.

## Restauração

```bash
./scripts/restaurar.sh /backup/estoque_2026-12-02_030000.sql.gz
```
O script **apaga o banco atual** e põe no lugar o do arquivo. Por isso pede para digitar `RESTAURAR` (ou `CONFIRMAR=sim`, para rodar sem perguntar). Ele:
1. confere se o arquivo existe e se o gzip está íntegro (senão, para sem mexer em nada);
2. faz um backup do estado atual em `BACKUP_DIR` (para desfazer a restauração, se preciso);
3. para a API (ninguém grava durante a restauração);
4. apaga e recria o banco `estoque`, e carrega o arquivo (para no primeiro erro);
5. sobe a API e espera ela ficar saudável.

Todos os dados voltam ao momento do backup, inclusive a numeração das vendas (a próxima venda continua a sequência do backup, sem lacuna) e os usuários com as senhas daquela data. O que foi gravado depois do backup se perde (mas fica no backup de segurança do passo 2).

**Teste a restauração de tempos em tempos**, num ambiente de teste (abaixo), com o backup mais recente. Um backup só vale se restaura.

### Testado em 2026-12-02

Num banco de teste (projeto `estoque-teste`, PostgreSQL 16.16), com dados criados pela API: 6 produtos, 2 vendas (uma com pagamento misto e troco), 1 devolução e o caixa aberto.
1. Backup gerado com `scripts/backup.sh` (8 KB).
2. Depois do backup, foram feitas mais uma venda, um produto novo e uma sangria.
3. `scripts/restaurar.sh` levou 1 min 33 s, incluindo parar e subir a API.
4. O dump de dados depois da restauração ficou **idêntico, byte a byte**, ao de antes do backup.
5. A API voltou a funcionar: o login funcionou, o produto criado depois do backup não existe mais, os saldos voltaram e a venda seguinte recebeu o nº 3, sem lacuna.
6. O backup de segurança (passo 2 do script) guardou o estado com as mudanças.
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
| `Defina DB_USER no arquivo .env` | `.env` ausente ou incompleto (passo 2). |
| `502 Bad Gateway` | A API está subindo ou caiu. `docker compose ps` e `docker compose logs app`. |
| A API não fica "healthy" | Veja `docker compose logs app`: senha do banco errada (o volume guarda a senha da primeira subida; mudar `DB_PASSWORD` depois exige mudar também no PostgreSQL) ou migração com erro. |
| Certificado não emitido (aviso no navegador com domínio real) | DNS ainda não aponta para o servidor, ou a porta 80/443 está fechada. `docker compose logs proxy`. |
| `port is already allocated` | Outro programa (ou outro projeto do compose) usa a 80 ou a 443. |
| A tela não mudou depois de atualizar | O `index.html` não fica em cache; recarregue a página (Ctrl+F5) e confira se o `--build` rodou. |

Logs: `docker compose logs -f app` (API), `proxy` (acessos e certificados), `db`.
