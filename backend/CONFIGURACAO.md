# Configuração do backend

## Banco de dados

O backend usa uma única configuração PostgreSQL para execução local e Railway. O driver PostgreSQL conecta ao projeto Supabase existente; não há fallback para PostgreSQL local nem seleção por perfil.

Estas três variáveis são obrigatórias:

- `DB_URL`
- `DB_USER`
- `DB_PASSWORD`

O Spring Boot cria o `DataSource` a partir dessas propriedades e exige SSL (`sslmode=require`). Se alguma variavel obrigatoria estiver ausente, a resolucao da configuracao falha durante a inicializacao informando seu nome. A aplicacao mantem `spring.jpa.hibernate.ddl-auto=validate`; o Hibernate valida o esquema e nao aplica migracoes nem cria ou altera tabelas.

`GET /api/config/database` informa o provedor configurado (`SUPABASE`); esse endpoint não verifica disponibilidade ou saúde da conexão.

## Execução local

Configure as tres variaveis no ambiente do processo ou em `.env` ignorado pelo Git na raiz. `application.properties` importa explicitamente `.env` do diretorio atual ou do diretorio pai, suportando inicializacao pela raiz do repositorio ou por `backend`; o ambiente do processo tambem e aceito.

Para disponibilizar o Uber no seletor de navegação do frontend estático, configure `PORTO_AJUDA_UBER_CLIENT_ID` com o Application ID público do app Uber no `.env` da raiz e gere `public/runtime-config.js` antes de iniciar o backend:

```powershell
node scripts/generate-public-config.cjs
```

O arquivo gerado contém somente essa configuração pública e é ignorado pelo Git. No build da Vercel, defina a mesma variável no painel do projeto; o `buildCommand` gera o arquivo automaticamente. Não configure Client Secret nem Access Token no frontend.

Execute o backend a partir de `backend` com `mvnw.cmd spring-boot:run` no Windows ou `./mvnw spring-boot:run` em Unix. O backend usará as mesmas variáveis e o mesmo Supabase usados pelo deploy.

O `.env` usa exclusivamente `DB_URL`, `DB_USER` e `DB_PASSWORD` para o datasource. O usuario pelo pooler Supabase deve preservar o identificador de projeto exigido pelo provedor.

### Smoke local somente leitura

O perfil `smoke` é opt-in: não existe `spring.profiles.active` padrão e produção não o ativa automaticamente. Ele mantém `spring.jpa.hibernate.ddl-auto=validate`, força `spring.datasource.hikari.read-only=true` e configura cada conexão PostgreSQL com `SET default_transaction_read_only=on`. Antes de criar o contexto, o preflight abre uma conexão somente leitura e exige Supabase, banco `postgres`, a role efetiva proprietária das tabelas de sessão e controle administrativo, acesso de leitura a `usuarios` e leitura somente; não imprime URL, hostname, role ou credenciais.

Para iniciar, primeiro confira localmente que o `DB_URL` já configurado aponta para o projeto Supabase de desenvolvimento. Depois, no PowerShell, a partir de `backend`, execute:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'smoke'
$env:PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE = 'true'
.\mvnw.cmd spring-boot:run
```

O perfil desativa seed de papéis, rotinas de limpeza, retenção da Sophie, entrega de outbox administrativo, workers de IA e atualização de notícias. A flag `APP_SUPPORT_ASSISTANT_ACTION_RETENTION_WORKER_ENABLED` (propriedade `app.support-assistant.action-retention-worker.enabled`) permanece `true` por padrão fora do perfil. Como variáveis do processo têm precedência sobre arquivos de configuração, o preflight recusa o smoke se um override ambiental reativar qualquer tarefa, desligar a proteção read-only, trocar `ddl-auto` ou alterar a porta.

O perfil não desativa filtros de segurança. Durante o smoke, limite as requisições a `GET` público e a uma leitura privada sem credenciais; não envie formulários, não chame fluxos de recuperação/autenticação e não use rotas administrativas que executem ações. A proteção read-only do PostgreSQL também rejeita gravações acidentais nesse processo.

Após encerrar o processo, remova a seleção temporária do perfil e a confirmação:

```powershell
Remove-Item Env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
Remove-Item Env:PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE -ErrorAction SilentlyContinue
```

Não defina essas variáveis no serviço de produção. Não use o perfil para aplicar schema ou executar migrações.

## Doações avulsas e webhook Stripe

Antes de iniciar o backend com a versão que persiste doações avulsas, revise e aplique manualmente `src/main/resources/db/manual/20261123_direct_donation_stripe.sql` no PostgreSQL configurado. O Hibernate está em modo `validate` e não executa essa migração. A migração deve preservar os dados PIX antigos e permitir que novos checkouts Stripe não preencham campos específicos de PIX.

Configure `STRIPE_SECRET_KEY` (a chave secreta da Stripe) no backend. O nome `SECRET_KEY` permanece aceito como compatibilidade legada. Configure também `STRIPE_DONATION_WEBHOOK_SECRET` para o signing secret do endpoint de doações e `STRIPE_CAMPAIGN_WEBHOOK_SECRET` para campanhas. Não coloque signing secrets no frontend nem os registre em logs.

No Stripe, cadastre `https://<APP_BACKEND_URL>/stripe/donation-webhook` como endpoint de eventos de contas conectadas para `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed` e `checkout.session.expired`. A assinatura é verificada no corpo bruto recebido; eventos repetidos são deduplicados por ID. Sem o signing secret, o endpoint de doações retorna indisponível e não confirma pagamentos.

## Railway

O repositorio nao contem arquivo versionado de configuracao Railway. Cadastre `DB_URL`, `DB_USER` e `DB_PASSWORD` no painel de variaveis do servico. A execucao local e o deploy usam a mesma configuracao PostgreSQL, sem alternancia por perfil.

### Comandos de build e inicializacao

Configure o Root Directory do servico como `backend`. Com Java 21, use `./mvnw -B -DskipTests package` como build command e `java -jar target/aplicacao-osc-0.0.1-SNAPSHOT.jar` como start command. Se o Root Directory permanecer na raiz do repositorio, ajuste os caminhos para incluir `backend/`.

O JAR executavel e produzido pelo `spring-boot-maven-plugin`; o build tambem gera `aplicacao-osc-0.0.1-SNAPSHOT.jar.original`, que nao e executavel. O padrao atual `target/*jar` nao corresponde ao arquivo `.jar.original`, mas o caminho explicito evita ambiguidade se outros JARs forem adicionados. O Spring Boot le a porta dinamica de `PORT` por `server.port=${PORT:8080}`, sem precisar duplicar a porta no comando. O POM define Java 21 e nao declara um perfil Maven `production`; `-Pproduction` gera apenas um aviso e nao ativa um perfil Spring.

As outras variáveis obrigatórias da aplicação são `ALLOWED_ORIGINS`, `APP_FRONTEND_URL`, `APP_BACKEND_URL`, `RESEND_API_KEY`, `MAIL_FROM`, `SUPABASE_URL`, `SUPABASE_SECRET_KEY` e `SUPABASE_BUCKET_PUBLICO`. `PORT` e `APP_COOKIES_SECURE` têm valores padrão; `MAIL_TO` é opcional.

## SMS Mais

O backend envia SMS somente pelo servidor, usando `SMSMAIS_TOKEN`. `SMSMAIS_ENVIRONMENT` aceita `sandbox` ou `production` e assume `sandbox` quando omitido. No sandbox o backend exige token com prefixo `sbx_`; em produção rejeita tokens com esse prefixo. A SMS Mais documenta o mesmo endpoint para ambos os ambientes: tokens `sbx_` simulam a entrega sem enviar nem cobrar.

Opcionalmente, `SMSMAIS_CONNECT_TIMEOUT` e `SMSMAIS_READ_TIMEOUT` configuram os limites de conexão/resposta (padrões 3s e 5s). A ausência de token não impede o restante da aplicação de iniciar; uma tentativa de envio sem configuração falha com erro sanitizado. Timeout não é repetido automaticamente, pois o resultado remoto pode ser desconhecido; reenvios seguros devem reutilizar o mesmo `externalId`. O serviço apenas entrega o texto recebido e não gera nem valida códigos.
## Autenticação administrativa (fases 1 e 2)

`ADMIN_SMS_VERIFICATION_ENABLED` controla exclusivamente o segundo código por SMS no login administrativo e assume `false` quando ausente. Com `false`, credenciais administrativas válidas continuam exigindo o código de e-mail; com `true`, o código SMS também é emitido e validado pelo backend. O cliente recebe apenas a indicação do próximo fator e não pode dispensar um fator exigido pelo desafio. Desafios ainda não concluídos que foram emitidos com SMS são invalidados ao serem retomados após a opção ser desligada; o usuário precisa iniciar um novo login. A integração SMS Mais e suas credenciais permanecem disponíveis para reativação. Essa opção não afeta SMS de outros fluxos.

Configure `ADMIN_AUTH_CODE_PEPPER` como segredo aleatório de pelo menos 32 bytes no ambiente do backend. Ele protege os HMACs dos OTPs/identificadores e deriva a chave AES-GCM do outbox. O fluxo falha fechado se o segredo não estiver disponível. Não grave esse valor no frontend ou em logs.

O desafio e as entregas exigidas pela configuração vigente são gravados atomicamente (e-mail sempre; SMS opcional). Os códigos de entrega ficam cifrados com AES-GCM no outbox até o envio e são apagados após sucesso ou falha. Workers consultam o outbox com `FOR UPDATE SKIP LOCKED`, permitindo várias instâncias sem que elas consumam a mesma entrega. Se um processo cair depois de o provedor aceitar a mensagem, a mesma entrega/código pode ser reenviada após a concessão expirar; isso não cria um novo desafio.

O corpo/status do início não distingue conta elegível, e o envio externo ocorre por worker depois do commit. Isso reduz o vazamento de tempo causado pelos provedores, mas não promete tempo constante: consulta de usuário, verificação da senha, gravação/auditoria e carga do banco ainda diferem.

Por padrão, `RAILWAY_PUBLIC_EDGE_IP_HEADER_ENABLED=false`, e o limitador usa o endereço do socket. Railway documenta `X-Real-IP` como o endereço observado no edge público e seu edge substitui cabeçalhos de entrada; para habilitar essa origem no serviço de produção, configure `RAILWAY_PUBLIC_EDGE_IP_HEADER_ENABLED=true` somente se todo tráfego de autenticação usar o ingresso HTTP público. O código ignora `X-Forwarded-For`, `Forwarded` e `CF-Connecting-IP`. Tráfego `*.railway.internal` não passa pelo edge e pode fornecer `X-Real-IP`; não habilite a confiança se esse tráfego puder chamar as rotas diretamente. Nenhuma variável do Railway foi alterada nesta tarefa. Railway informa que os detalhes do edge podem mudar; consulte [especificações de rede pública](https://docs.railway.com/networking/public-networking/specs-and-limits) antes de habilitar.

O SMS Mais entrega códigos da autenticação administrativa via worker; o backend continua gerando e validando os códigos.

Após a validação dos dois canais, o backend emite uma credencial aleatória de 256 bits. Só o SHA-256 dessa credencial é persistido. A credencial vai exclusivamente no cookie `PA_ADMIN_SESSION`, `HttpOnly`, com `Path=/admin` e validade de navegador limitada a 2 horas. Com `APP_COOKIES_SECURE=true` (padrão), o cookie usa `Secure; SameSite=None` para a futura origem cross-site; em desenvolvimento HTTP local, `APP_COOKIES_SECURE=false` produz `SameSite=Lax`. Não configure o modo inseguro em produção. No servidor, cada request administrativo revalida sessão, conta ativa e `ROLE_ADMIN`; a sessão expira após 20 minutos sem atividade ou ao completar 2 horas absolutas. Logout e revogação própria invalidam a credencial no banco e removem o mesmo cookie. Mudanças de senha/e-mail/telefone revogam sessões existentes; remoção de `ROLE_ADMIN` ou desativação bloqueia a próxima requisição administrativa e marca a sessão revogada.

Como os cookies são usados pelo frontend cross-site futuro, o cookie CSRF `XSRF-TOKEN` usa `SameSite=None` quando `APP_COOKIES_SECURE=true` e `Lax` no modo HTTP local; ele continua legível pelo cliente e não autentica. CSRF permanece habilitado em `/admin/**`, inclusive login MFA e logout. O frontend deve obter um token por `GET /usuario/csrf` e enviar o token no header indicado pela resposta (atualmente `X-XSRF-TOKEN`) em toda operação mutável. Não há exceção CSRF para rotas administrativas.

`M4` é a migração manual `db/manual/20261106_admin_privileged_sessions.sql`. Ela depende de M3 e não deve ser executada automaticamente. Não foram adicionadas variáveis de ambiente novas para sessão; `ADMIN_AUTH_CODE_PEPPER` continua obrigatório para a emissão/verificação MFA. `PA_ADMIN_SESSION` exige HTTPS porque é sempre `Secure`; não desative essa flag para testes ou deploy.
## Dashboard administrativo e hospedagem

Na hospedagem Vercel, `/admin` e uma rota estatica reescrita para `/admin/index`. O HTML inicial contem somente estrutura e placeholders; o navegador consulta `GET /admin/auth/session` antes de solicitar indicadores em `GET /admin/dashboard/overview`. A pagina estatica nao pode devolver HTTP 401 com base no cookie HttpOnly mantido na origem separada da API. Sem uma sessao privilegiada, a tela de acesso negado e exibida e os endpoints da API recusam os dados; expiracao ou revogacao limpa os dados renderizados.

Quando a navegacao e atendida pelo Spring Boot, `GET /admin` encaminha para `/admin/index.html`, e tanto essa pagina quanto o caminho direto `/admin/index.html` exigem a sessao privilegiada validada pelo filtro. Os assets do painel sao empacotados a partir de `public/`; CSS e JavaScript ficam acessiveis, mas nao contem dados administrativos.

## Inicializadores e limpeza automática

- `DataInitializer` e `InitializeService` só criam os papéis `ADMIN`, `USUARIO` e `OSC` quando `APP_INITIALIZATION_SEED_ROLES=true`. A opção é falsa por padrão. O semeio consulta cada papel antes de inserir; habilite-a apenas de forma deliberada e em uma única instância.
- `LimpezaService.executarLimpezaAutomatica` só agenda a limpeza quando `APP_MAINTENANCE_CLEANUP_CRON` contém uma expressão cron explícita. Sem essa variável, a tarefa fica desativada. Ela pode excluir sessões inválidas, cadastros não confirmados e contas cujo prazo de exclusão venceu; não habilite em desenvolvimento local usando o banco compartilhado.
- Não há outro `CommandLineRunner` ou `ApplicationRunner` de inicialização de dados no backend.

## Logs e testes

SQL de aplicação não é exibido e os loggers de informações de conexão do Hibernate/Hikari ficam desativados. Credenciais não devem ser registradas nem colocadas em arquivos frontend. Não versione `.env`.

`AplicacaoOscApplicationTests` carrega o contexto Spring e pode conectar ao banco configurado; nao o execute para validar apenas esta configuracao. `OscPostgresPersistenceTest` e opt-in e recusa hosts que nao sejam loopback local; use somente PostgreSQL descartavel. Os testes isolados de contrato de configuracao nao inicializam contexto nem abrem conexao.
