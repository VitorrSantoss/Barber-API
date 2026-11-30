# Deploy em produção

Este guia sobe a barbearia completa num servidor Linux com Docker: front, API, MySQL, backup diário e HTTPS automático, tudo num domínio só.

```
                 https://barbearia.com.br
                           │
                    ┌──────┴──────┐
                    │    Caddy    │  HTTPS (Let's Encrypt), HSTS
                    └──┬───────┬──┘
              /api/*   │       │   /*
          (sem /api)   │       │
                ┌──────┴──┐  ┌─┴───────┐
                │   API   │  │  Front  │  Nginx (CSP, cabeçalhos)
                └────┬────┘  └─────────┘
                     │
                ┌────┴────┐     ┌──────────┐
                │  MySQL  │◄────┤  Backup  │  mysqldump diário -> ./backups
                └─────────┘     └──────────┘
```

Só o Caddy expõe portas (80 e 443). API, front e banco ficam numa rede interna do Docker. Como front e API estão no mesmo domínio, não há CORS entre eles e o WebSocket fica em `wss://SEU_DOMINIO/api/ws`.

## 1. Pré-requisitos

- Um servidor Linux (1 vCPU e 2 GB de RAM bastam para uma barbearia) com **Docker** e o plugin **docker compose**.
- Um **domínio** com registro DNS `A` (e `AAAA`, se houver IPv6) apontando para o IP do servidor.
- Portas **80 e 443** liberadas no firewall. Não libere a 3306 (MySQL) nem a 8080 (API).
- Os dois repositórios lado a lado no servidor:

```bash
git clone <url>/Barber-API.git
git clone <url>/Barber-Front.git
cd Barber-API
```

## 2. Configuração

```bash
cp .env.producao.example .env
chmod 600 .env
```

Preencha o `.env`. Gere cada segredo com `openssl rand -base64 48`:

| Variável | O que é |
| --- | --- |
| `DOMINIO`, `EMAIL_LETSENCRYPT` | Domínio do site e e-mail para avisos do certificado |
| `DB_USERNAME`, `DB_PASSWORD` | Usuário **próprio** da aplicação (nunca `root`). O MySQL cria esse usuário na primeira subida, com acesso só ao schema `barbearia` |
| `MYSQL_ROOT_PASSWORD` | Senha do root do MySQL (a aplicação não usa) |
| `JWT_SECRET` | Assina os tokens de login. Trocar derruba todos os logins |
| `BARBEIROS_SENHAS_INICIAIS` | Primeiro acesso: `Nome:123456,Outro:654321`. Cria os barbeiros. **Use senhas novas**, nunca as de desenvolvimento |
| `CLIENTES_DIAS_INATIVIDADE` | Prazo de retenção (LGPD): clientes sem atividade há mais dias são removidos/anonimizados |
| `PRIVACIDADE_VERSAO` | Versão da política de privacidade que o cliente aceita no cadastro |
| `BACKUP_HORA`, `BACKUP_RETENCAO_DIAS` | Horário do backup diário e quantos dias manter |
| `FRONT_DIR` e as variáveis do front | Pasta do Barber-Front e textos/horários exibidos no site |

A API **se recusa a subir** se a configuração for insegura: `JWT_SECRET` curto, CORS com `localhost`/`*`/`http`, usuário `root` ou senha do banco com menos de 12 caracteres. O motivo aparece no log (`docker compose logs api`).

## 3. Subir

```bash
docker compose up -d --build
docker compose ps          # todos "running"; api e mysql "healthy"
docker compose logs -f api # espere "Started BarbeariaApiApplication"
```

Confira:

```bash
curl https://SEU_DOMINIO/api/actuator/health   # {"status":"UP",...}
```

Na primeira subida o Flyway cria as tabelas e o Caddy emite o certificado (pode levar um minuto).

## 4. Primeiro acesso

1. Cada barbeiro entra no site com a senha definida em `BARBEIROS_SENHAS_INICIAIS` e **troca a senha** na hora (tela do balcão, ou `PUT /api/barbeiros/me/senha`).
2. Depois que todos trocaram, **esvazie** `BARBEIROS_SENHAS_INICIAIS` no `.env` e rode `docker compose up -d api`. Ela nunca sobrescreve uma senha existente, mas não deve ficar com senhas em texto no servidor.
3. Cadastre os serviços pelo front (tela de cadastros do balcão). Opcional: `scripts/seed_servicos.sql` tem uma lista de exemplo.
4. Novos barbeiros: cadastre pelo balcão e defina a senha com `PUT /api/barbeiros/{id}/senha`.

## 5. Backup

O container `backup` faz um `mysqldump` compactado todo dia às `BACKUP_HORA`, confere a integridade, grava um `.sha256` e apaga os arquivos mais antigos que `BACKUP_RETENCAO_DIAS`. Os arquivos ficam em `./backups/` no servidor.

```bash
docker compose exec backup bash /scripts/backup.sh               # backup agora
docker compose exec backup bash /scripts/testar-restauracao.sh   # prova que restaura
```

O **teste de restauração** restaura o backup mais recente num schema descartável (`barbearia_teste_restauracao`), compara as tabelas com a produção, confere a versão do schema e apaga o schema de teste. Ele não toca na produção. Rode depois do primeiro backup e **uma vez por mês**.

> **Um backup que só existe no próprio servidor some junto com ele.** Copie `./backups/` para fora todo dia: rclone para um bucket S3/Backblaze/Google Drive, ou o snapshot de volume do provedor. Exemplo com cron no servidor:
> `15 4 * * * rclone copy /caminho/Barber-API/backups remoto:barbearia-backups`

### Restaurar de verdade (desastre)

```bash
docker compose stop api
docker compose exec -e CONFIRMAR=sim backup bash /scripts/restaurar.sh /backups/ARQUIVO.sql.gz
docker compose start api
```

Antes de sobrescrever, o script faz um backup do estado atual.

## 6. Atualizar a aplicação

```bash
git -C ../Barber-Front pull
git pull
docker compose up -d --build
```

As migrations novas do Flyway rodam sozinhas na subida. Faça um backup antes de atualizar (`docker compose exec backup bash /scripts/backup.sh`).

## 7. Monitoramento e logs

- **Disponibilidade:** cadastre `https://SEU_DOMINIO/api/actuator/health` num monitor externo gratuito (UptimeRobot, Better Stack, Healthchecks.io) com alerta por e-mail/WhatsApp. Ele responde `UP` só quando a API **e** o banco estão de pé.
- **Logs:** `docker compose logs -f api`. Em produção saem em JSON (formato ECS), prontos para Loki/Grafana, Better Stack ou CloudWatch. Os logs não têm nome nem telefone de clientes. O Docker guarda até 10 arquivos de 20 MB da API (rotação automática).
- **Containers:** `restart: unless-stopped` religa tudo após queda ou reboot do servidor.

## 8. Segurança, resumo

- HTTPS obrigatório (o Caddy redireciona http para https) e HSTS.
- Todos os endpoints que alteram dados ou mostram dados pessoais exigem token (barbeiro ou cliente).
- Login do barbeiro e do cliente com bloqueio por tentativas: por IP, e também por telefone no caso do cliente. Atrás do Caddy a API enxerga o IP real de cada cliente.
- Limite de requisições por IP (login/cadastro, escritas e leituras). O balcão logado não entra no limite.
- Swagger desligado em produção; só `/actuator/health` e `/actuator/info` ficam expostos.
- Banco com usuário próprio, sem porta exposta.

## 9. Sem Docker (hospedagem gerenciada)

Se usar um MySQL gerenciado e rodar só o jar:

1. Crie o usuário da aplicação com `scripts/criar_usuario_banco.sql`.
2. `./mvnw -DskipTests package` e rode `java -jar target/barbearia-api-*.jar` com as variáveis `SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS` (o domínio do front, com https) e `APP_TIMEZONE`.
3. Ponha um proxy com HTTPS na frente e deixe-o enviar `X-Forwarded-For`/`X-Forwarded-Proto`. Se o proxy não estiver numa rede privada (10.x, 172.16-31.x, 192.168.x), configure `server.tomcat.remoteip.internal-proxies` com o IP dele.
4. Configure backup no provedor do banco **e** teste a restauração.
