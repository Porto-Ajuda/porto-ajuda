# Porto Ajuda — auditoria pré-exposição

**Data:** 26/11/2026  
**Escopo:** revisão estática do repositório e execução de testes existentes isolados.  
**Resultado atualizado em 28/11/2026:** **NO-GO para declarar o lote 01 validado em produção/preview**: o JavaScript publicado ainda é anterior ao lote. A cópia estática local contém a versão nova e confirmou busca no navegador nos quatro catálogos; a JVM local iniciou antes das alterações e seu código backend atual não pôde ser comprovado. A validação autenticada/admin, o cálculo backend em runtime e a confirmação Stripe sandbox seguem pendentes. PA-AUD-001 permanece reclassificado conforme contexto do usuário; PA-AUD-002 segue sem evidência de produção.

## 1. Resumo executivo

A aplicação tem arquitetura reconhecível: frontend estático em `public/`, publicação configurada para Vercel em `vercel.json`, backend Java 21/Spring Boot/Maven em `backend/`, PostgreSQL acessado por Supabase e implantação Railway documentada. A configuração do Hibernate usa `ddl-auto=validate`; não há migração executada nesta auditoria. O workspace estava na branch `main`, 13 commits atrás de `origin/main`, com alterações locais pendentes, todas preservadas. A atualização de contexto do usuário confirma que o Supabase compartilhado é intencionalmente o banco de desenvolvimento; PA-AUD-001 deixa de ser classificado como erro. Ainda existe risco operacional em iniciar instâncias simultâneas devido a workers/filas compartilhados.

Foram considerados **76 itens funcionais** no checklist original. Na Fase 2 foram feitos testes de navegador somente de leitura no site publicado, incluindo rotas públicas, busca, localização manual, mapa, abas de ONG, painel administrativo anônimo, acessibilidade e viewports. Um processo Java já ocupava `localhost:8080`; não foi iniciado outro backend. Não foram usados logins, criadas contas, submetidos formulários, enviados relatos, iniciados checkouts ou feitas mutações no banco.

Resultados automatizados observados na auditoria anterior: frontend **230/232 aprovados**, com duas falhas em expectativas textuais; backend **37 testes unitários selecionados aprovados**. No lote de correções de 28/11/2026, as expectativas foram convertidas para verificações de comportamento e a suíte frontend completa passou **237/237**. Também passaram **34 testes unitários** de duração/candidaturas e **25 testes focados** de registro/persistência de ONG; total do lote: **296 execuções, 296 aprovadas**, sem conexão a banco. Os conjuntos e limites estão detalhados na seção 11; nenhum resultado representa validação de produção.

Principais limitações ainda abertas: o checkout da campanha examinada estava desativado por falta de conta Stripe conectada; o runtime autenticado continua sem teste. A flag RBAC de produção e as atribuições existentes não puderam ser verificadas. A rota `/contribuicao` foi confirmada como obsoleta e removida do checkout; busca e asset Sophie passaram por checagem local no navegador, mas a versão pública segue antiga. Totais históricos de voluntariado não foram e não serão regravados por este lote; agregados antigos podem continuar divergindo das somas por participante.

## 2. Método, limites e preservação

1. Inspeção de Git, estrutura do frontend/backend, configuração Vercel/Railway/Supabase, segurança, rotas, código e testes existentes.
2. Execução da suíte Node existente em `tests/frontend/*.test.cjs`.
3. Execução seletiva de testes unitários backend sem contexto Spring e sem banco: CPF/CNPJ, duração, catálogo/permissões RBAC, sanitização e autorização administrativa.
4. Não houve login, cadastro, upload, mutação de conteúdo, chamada a serviço pago, acesso ao painel de produção, migração, carga, nem operação contra PostgreSQL.
5. Não foram iniciados serviços nem alterados fontes. O único arquivo criado é este relatório. O arquivo `.env` foi identificado como ignorado pelo Git; nenhum valor de segredo, URL de banco ou dado pessoal foi copiado para este relatório.

O status Git observado foi `main...origin/main [behind 13]`. Havia alterações modificadas e arquivos não rastreados, inclusive em `OscService.java`, `application.properties`, UI de perfil e candidaturas, testes e SQL manual. Esses itens preexistentes não são atribuídos à auditoria. O patch de registro de ONG permaneceu intacto.

`PASS` significa que o comportamento indicado foi exercitado no escopo declarado. `PARTIAL` significa que apenas uma camada/unidade ou parte do contrato foi exercitada, ou que há inconsistência conhecida. `NOT TESTED` indica falta de execução suficiente para concluir. `NOT IMPLEMENTED` só seria usado após confirmação de ausência; não foi inferido apenas porque não houve execução.

## 3. Infraestrutura e arquitetura

| Verificação | Status | Evidência e limite |
|---|---|---|
| Branch e estado do workspace | PASS (inspeção Git) | `main`, 13 commits atrás, modificações e arquivos não rastreados já existentes. |
| Frontend/build de publicação | PARTIAL | Site estático servido a partir de `public/`; `vercel.json` define `outputDirectory: public` e rewrites. Não foi feito deploy nem build de preview. |
| Backend/build Java | PARTIAL | POM declara Spring Boot 4.0.9 e Java 21. Maven executou as fases de compilação/teste e 37 testes selecionados; incremental reportou fontes atualizadas (`Nothing to compile`). O package completo/deploy não foi validado. |
| PostgreSQL/Supabase | PARTIAL | Driver PostgreSQL, SSL obrigatório, credenciais via ambiente e `ddl-auto=validate`; a configuração de execução local usa o mesmo Supabase descrito para Railway (`backend/CONFIGURACAO.md:5-21`). Sem conexão de runtime nesta auditoria. |
| Vercel | PARTIAL | Rewrites configurados. Não houve verificação de domínio, variáveis, build remoto ou preview publicado. |
| Railway | PARTIAL | O repositório não contém configuração versionada Railway; comandos e variáveis são documentados manualmente (`backend/CONFIGURACAO.md:25-35`). Estado do serviço e variáveis do painel não foram acessados. |
| Variáveis/segredos | PARTIAL | `.env` ignorado pelo Git e `.env.example` presente. Nomes foram comparados sem expor valores. Não foi possível confirmar a configuração Railway/Supabase efetiva. |
| API, CORS e separação de origem | PARTIAL | `modoBack.js` direciona localhost para `http://localhost:8080` e demais hosts para `https://api.portoajuda.com.br`; CORS aceita a lista `ALLOWED_ORIGINS` com credenciais (`CorsConfig.java:17-50`). Nenhum preflight HTTP foi executado. |
| Dependências | PARTIAL | Maven resolveu/compilou o recorte executado. Não há `package.json`; frontend usa módulos estáticos e testes Node nativos. Não foi executado scanner de vulnerabilidade/SBOM. |

## 4. Cobertura funcional

Os 76 itens abaixo foram mapeados conforme o checklist. `NOT TESTED` não quer dizer que a implementação não exista; quer dizer que não foi demonstrada em fluxo de runtime. Testes unitários citados em outra coluna não validam a integração completa.

| Domínio | Funcionalidade | Status | Evidência/limite |
|---|---|---|---|
| Autenticação e usuários | Cadastro | PARTIAL | Testes de lógica frontend cobrem validação/reset; submissão real e persistência não testadas. |
| | Verificação de e-mail | NOT TESTED | Sem envio/consumo de token. |
| | Login | PARTIAL | Há testes de UI, CSRF e recuperação de sessão; sem autenticação HTTP real. |
| | Logout | NOT TESTED | Sem sessão local de runtime. |
| | Recuperação de senha | NOT TESTED | Integração de e-mail e token não executados. |
| | Alteração de senha | NOT TESTED | Sem mutação de conta de teste. |
| | Expiração de sessão | PARTIAL | Casos unitários de autorização/cookie, sem expiração real via HTTP. |
| | Refresh e rotação de token | PARTIAL | Código e testes frontend existentes; nenhum ciclo de refresh de runtime. |
| | Edição de perfil | NOT TESTED | Não foi criada conta isolada. |
| | Preferências de conta/acessibilidade | NOT TESTED | Não houve gravação/leitura via API. |
| | Validações de entrada | PARTIAL | Testes de CPF/CNPJ e formulários cobrem parte das regras; backend HTTP não exercitado. |
| | Restrição etária | PARTIAL | Teste frontend cobre aniversário de 16 anos, datas futuras/impossíveis e limite de idade; validação servidor não demonstrada. |
| Gestão de ONGs | Cadastro de ONG | PARTIAL | Patch local e testes existentes preservados; nenhum fluxo HTTP/PostgreSQL executado. |
| | Validação de CNPJ | PARTIAL | `CnpjTest` passou; consulta remota CNPJá não executada. |
| | Envio/validação documental | NOT TESTED | Sem upload ou análise de documento. |
| | Aprovação/rejeição | NOT TESTED | Sem painel/admin em runtime. |
| | Edição de perfil da ONG | NOT TESTED | Sem autenticação de membro. |
| | Gestão de membros | NOT TESTED | Sem dados de teste isolados. |
| | Gestão de papéis | PARTIAL | Regras de autorização e catálogo unitários passaram; concessão/revogação HTTP não testadas. |
| | Transferência de titularidade | NOT TESTED | Sem fluxo real ou teste de integração local descartável. |
| | Múltiplos vínculos de ONG | NOT TESTED | Lógica frontend tem cobertura parcial; consulta autorizada não exercitada. |
| | Visibilidade ativa/inativa | NOT TESTED | Nenhuma consulta a banco/API. |
| | Acesso a páginas restritas | PARTIAL | Guardas e caminhos foram inspecionados; não houve tentativa anônima/autenticada em runtime. |
| Publicações | Criação | NOT TESTED | Sem envio autenticado. |
| | Edição | NOT TESTED | Sem envio autenticado. |
| | Exclusão | NOT TESTED | Sem envio autenticado. |
| | Upload de imagem | PARTIAL | Processador e lógica de crop existem/testes frontend passaram; upload ao storage não executado. |
| | Visibilidade pública | NOT TESTED | Sem consulta ao feed local. |
| | Busca/filtros | PARTIAL | Contratos frontend e catálogo testados em mocks/unidades; sem dados reais. |
| | Denúncia | PARTIAL | Testes de formulário/contrato frontend existem; endpoint e persistência não executados. |
| | Randomização da página inicial | PARTIAL | Testes de shuffle/frontend passaram; feed real não consultado. |
| Voluntariado | Criar/editar vaga | NOT TESTED | Sem conta ONG isolada. |
| | Candidatura | PARTIAL | Testes de contrato frontend passaram; endpoint e gravação não executados. |
| | Cancelamento de candidatura | PARTIAL | Testes frontend cobrem estado/conflito; sem request real. |
| | Aprovação/rejeição de candidato | NOT TESTED | Sem sessão de gestor. |
| | Limites de vagas | PARTIAL | Código usa bloqueio transacional e teste unitário selecionado da duração passou; concorrência PostgreSQL não exercitada. |
| | Datas e estados | PARTIAL | Regras/enum e testes estáticos existentes; sem cenário de API. |
| | Prevenção de duplicatas | NOT TESTED | Sem teste concorrente/dados isolados. |
| | Randomização da página inicial | PARTIAL | Testes de shuffle passaram; feed não foi obtido. |
| Doações | Criar/editar campanha | NOT TESTED | Sem sessão de ONG. |
| | Visibilidade de campanha | NOT TESTED | Sem leitura de feed real. |
| | Checkout/pagamento sandbox | NOT TESTED | Nenhum checkout foi iniciado. |
| | Validação de valor | PARTIAL | Conversão de centavos possui teste frontend; nenhuma cobrança sandbox. |
| | Meta da campanha | PARTIAL | Contrato e valores inspecionados; sem persistência. |
| | Consistência do status | NOT TESTED | Sem evento/consulta Stripe. |
| | Webhook | NOT TESTED | Assinatura e idempotência não exercitadas. |
| | Randomização da página inicial | PARTIAL | Testes do frontend passaram para shuffle; campanha real não consultada. |
| Busca e recomendações | Busca sem acento | NOT TESTED | Sem comparação em API/dados indexados. |
| | Busca sem diferença de caixa | NOT TESTED | Sem comparação em runtime. |
| | Pontuação/espaçamento | NOT TESTED | Sem consulta real com entradas variadas. |
| | Filtro por causa | PARTIAL | Taxonomia e contratos frontend inspecionados; backend/db não consultados. |
| | Preferências do usuário | NOT TESTED | Sem usuário e persistência de preferências. |
| | Pontuação de recomendação | PARTIAL | Testes frontend de personalização/modelo existem; validação com dados de produção não feita. |
| | Estado sem resultados | PARTIAL | Tratamento de estados frontend coberto por testes; endpoint não executado. |
| | Busca por localização | PARTIAL | Testes de normalização e geolocalização de catálogo passaram; geocodificador real não consultado. |
| | Endereço manual | PARTIAL | Testes de cidade/UF/CEP passaram; resposta de provedor externo não validada. |
| | Localização atual | NOT TESTED | Nenhum navegador com permissão de geolocalização foi usado. |
| | Renderização de mapa | NOT TESTED | Sem navegador e sem serviço cartográfico em runtime. |
| | Cálculo de distância | PARTIAL | Teste unitário de distância passou; dados/localizações reais não verificados. |
| Sophie | Conversa | NOT TESTED | Assistente e IA estão desligados por padrão nas propriedades (`application.properties:90-98`); serviço externo não chamado. |
| | Contexto | NOT TESTED | Sem conversa de runtime. |
| | Ajuda de navegação | PARTIAL | Capacidades e documentação estáticas; nenhum roteiro executado. |
| | Prévia de candidatura | PARTIAL | Código e testes de frontend existem; sem autenticação. |
| | Confirmação para ação sensível | NOT TESTED | Sem tentativa de ação sensível. |
| | Bloqueio de ação não autorizada | NOT TESTED | Sem sessão de teste. |
| | Erros/indisponibilidade/precisão/acessibilidade | NOT TESTED | Sem provedor e UI ativos para teste. |
| Administração | Login administrativo | PARTIAL | Testes unitários RBAC passaram; autenticação de dois fatores e canais não foram executados. |
| | Separação de sessão comum/admin | PARTIAL | Filtros/cookies foram inspecionados; sem request autenticado real. |
| | Restrições por permissão | PARTIAL | 21 testes unitários selecionados de autorização/catálogo/invariantes passaram; sem banco/HTTP. |
| | Atribuição de denúncias | NOT TESTED | Nenhum painel ativo. |
| | Aprovação/rejeição de denúncias | NOT TESTED | Nenhuma decisão emitida. |
| | Moderação de usuário/ONG | NOT TESTED | Sem dados isolados. |
| | Pontos de penalidade | NOT TESTED | Feature desligada por padrão (`application.properties:51`). |
| | Restrições temporárias/permanentes | NOT TESTED | Sem aplicação de sanção. |
| | Recursos/apelações | NOT TESTED | Sem decisão e sem sessão admin. |
| | Histórico/auditoria administrativa | NOT TESTED | Logs persistidos não foram inspecionados no banco. |

## 5. Achados e issues

### PA-AUD-001 — Banco compartilhado de desenvolvimento (reclassificado)

- **Status:** **NÃO É ISSUE** após a correção de contexto do usuário em 27/11/2026.
- **Funcionalidade afetada:** uso do Supabase como banco compartilhado do ambiente de desenvolvimento.
- **Severidade:** informativa; não se aplica como defeito de arquitetura nesta fase.
- **Evidência:** `backend/CONFIGURACAO.md:5-21,25-30` e `application.properties:1,54-57` descrevem o compartilhamento; o usuário confirmou que ele é intencional durante o desenvolvimento.
- **Risco remanescente, separado do achado:** instâncias locais e Railway podem consumir as mesmas filas, agendamentos e recursos externos. Esse é o motivo para não iniciar uma segunda instância nesta rodada, não uma alegação de que o banco compartilhado seja configuração incorreta.

### PA-AUD-002 — RBAC administrativo depende de flag publicada

- **Funcionalidade afetada:** separação de permissões entre administradores e acesso às operações administrativas.
- **Severidade:** **P1 — Alta**, caso a variável não esteja `true` no Railway; o valor remoto não foi verificado.
- **Arquivos/linhas:** `backend/src/main/resources/application.properties:42`; `backend/src/main/java/com/portoajuda/aplicacao_osc/admin/AdminAuthorizationService.java:22-30,48-57,227-233`; `.env.example:24`.
- **Reprodução:** iniciar sem `ADMIN_RBAC_ENFORCEMENT_ENABLED`; consultar capabilities administrativas e usar sessão de administrador legado. Testes unitários de autorização foram executados, mas não houve runtime.
- **Esperado:** produção aplica atribuições de perfil/permissões administrativas, com negação por padrão.
- **Observado:** a propriedade padrão é `false`. Nesse modo, `legacyPermission` retorna `true` para permissões amplas como leitura privada de ONG, desativação/restauração de ONG, publicação, edição/exclusão de conteúdo e leitura do dashboard. O `.env.example` define a variável como `true`; o `.env` local também está configurado para `true`. Não foi possível inspecionar o painel Railway.
- **Evidência técnica:** `hasPermission` muda de comportamento com a flag; `legacyPermission` concede as permissões listadas. A sessão privilegiada ainda exige autenticação administrativa, mas o nível fino de perfil é desativado.
- **Causa provável:** migração de RBAC suportada por modo de compatibilidade legado e variável operacional necessária.
- **Correção recomendada:** confirmar antes da exposição que Railway tem `ADMIN_RBAC_ENFORCEMENT_ENABLED=true`, e adicionar um health/configuration check que falhe fechado se o painel/permissões exigir RBAC e a flag estiver desligada.
- **Esforço estimado:** P se apenas verificar/configurar Railway; M se for necessário endurecer a validação de inicialização.
- **Risco de regressão:** administradores ainda sem perfil/atribuição válida podem perder acesso após ativar enforcement; provisionamento e matriz de permissões precisam ser conferidos previamente.

### PA-AUD-003 — Teste de duração exige expressão de soma anterior

- **Funcionalidade afetada:** conclusão de candidaturas e totalização de horas voluntárias.
- **Severidade:** **P3 — Baixa** para a funcionalidade; a suíte fica com um alarme de regressão não confiável.
- **Arquivos/linhas:** `tests/frontend/candidaturas.test.cjs:192-200`; `backend/src/main/java/com/portoajuda/aplicacao_osc/service/CandidaturaVoluntariadoService.java:193-243`; `backend/src/main/java/com/portoajuda/aplicacao_osc/service/VolunteerDuration.java:13-38`.
- **Reprodução:** executar `node --test tests/frontend/candidaturas.test.cjs`; falha na asserção de código-fonte que espera `totalMinutes += participantMinutes`.
- **Esperado:** teste valida o contrato de duração e a soma da implementação atual, sem depender de uma expressão intermediária específica.
- **Observado:** o backend atual usa `BigDecimal totalHours.add(participantHours)`, valida horas por participante e limite agregado. `VolunteerDurationTest` passou (3/3). Não há evidência de que a soma de horas em runtime falhe; o teste está preso ao algoritmo/nomes anteriores.
- **Evidência técnica:** saída TAP identifica `tests/frontend/candidaturas.test.cjs:200`; o serviço executa soma decimal e aplica limites.
- **Causa provável:** teste de regressão baseado em regex não atualizado após mudança de representação de minutos inteiros para horas decimais.
- **Correção recomendada:** substituir a asserção textual por teste de comportamento com entradas/saída de soma, incluindo limite e arredondamento.
- **Esforço estimado:** P (até meio dia).
- **Risco de regressão:** reescrever teste sem preservar precisão/limite pode deixar passar erro de arredondamento ou aceitação de horas inválidas.

### PA-AUD-004 — Teste CSS falha por correspondência textual rígida

- **Funcionalidade afetada:** acordeão de moderação de ONGs no perfil.
- **Severidade:** **P3 — Baixa** para a funcionalidade; reduz confiança da suíte.
- **Arquivos/linhas:** `tests/frontend/profile-regressions.test.cjs:23-40`; `public/styles/perfil.css:1118-1135`; `public/pages/perfil.html:805-809`.
- **Reprodução:** executar `node --test tests/frontend/profile-regressions.test.cjs`; regex exige `.organizations > summary { display:flex; ...` em uma linha e sem espaços ao redor do combinador.
- **Esperado:** validação tolera formatação CSS equivalente ou verifica estilo computado/DOM.
- **Observado:** seletor existente está formatado como `.moderation-profile__organizations>summary` e contém `display: flex`, `width: 100%` e `min-height: 50px`; HTML usa `<details>/<summary>`. A funcionalidade visual não foi exercitada em navegador.
- **Evidência técnica:** a falha foi a asserção de regex na linha 39; a regra equivalente está nas linhas 1118-1135.
- **Causa provável:** regex confunde whitespace/estilo com ausência da regra.
- **Correção recomendada:** testar CSS com parser/estilo calculado ou normalizar whitespace antes da comparação.
- **Esforço estimado:** P (até meio dia).
- **Risco de regressão:** um teste permissivo demais pode aceitar regra inativa ou seletor que não alcança o elemento.

### PA-AUD-005 — Variável de token SMS divergente no modelo de ambiente

- **Funcionalidade afetada:** segundo fator administrativo por SMS.
- **Severidade:** **P3 — Baixa** (erro de configuração pode deixar entrega SMS indisponível).
- **Arquivos/linhas:** `.env.example:36-39`; `backend/src/main/resources/application.properties:30-34`; `backend/CONFIGURACAO.md` seção “SMS Mais”.
- **Reprodução:** configurar somente `SMSMAIS_API_TOKEN` conforme o comentário do exemplo e solicitar desafio administrativo.
- **Esperado:** exemplo e aplicação usam o mesmo nome de variável documentado.
- **Observado:** o backend lê `SMSMAIS_TOKEN`; o exemplo menciona `SMSMAIS_API_TOKEN` e também lista `SMSMAIS_TOKEN`. A configuração local atual usa o nome que o backend lê, mas nada confirma as variáveis remotas.
- **Evidência técnica:** `application.properties:31` referencia `${SMSMAIS_TOKEN:}`; o `.env.example` lista dois nomes.
- **Causa provável:** renomeação de variável incompleta no modelo/comentário.
- **Correção recomendada:** manter um único nome canônico no exemplo e na documentação; validar sandbox com credencial de teste.
- **Esforço estimado:** P.
- **Risco de regressão:** renomear apenas um lado pode interromper entrega do MFA; manter alias temporário pode mascarar variável errada.

## 6. Segurança

| Controle | Status | Observação |
|---|---|---|
| Autorização e separação admin/usuário | PARTIAL | Filtros administrativos limpam o principal JWT comum em `/admin`; annotations RBAC presentes. Execução unitária seletiva passou, sem prova HTTP. Ver PA-AUD-002. |
| IDOR e escopo por ONG/usuário | NOT TESTED | O código contém consultas e regras de escopo, mas não foi executada matriz de usuários e recursos cruzados. |
| Elevação de privilégio/contas suspensas | NOT TESTED | Nenhum token/usuário isolado ou endpoint administrativo foi exercitado. |
| JWT, expiração, rotação/reuso de refresh | PARTIAL | Tokens/cookies e serviço de sessão existem; não houve replay, rotação concorrente ou expiração de runtime. |
| CSRF | PARTIAL | CSRF habilitado e ignorado apenas no webhook Stripe (`SecurityConfiguration.java:51-63`); mutations frontend têm testes de contrato. Sem teste HTTP de token ausente/inválido. |
| CORS | PARTIAL | Allowlist de origens explícita, credenciais habilitadas. Valor da allowlist de deploy e comportamento de browser não confirmados. |
| SQL injection | NOT TESTED | Repositórios/queries foram inspecionados parcialmente; não houve fuzzing/DAST. Queries dinâmicas completas não foram auditadas uma por uma. |
| XSS | NOT TESTED | Alguns fluxos usam renderização segura/testes de moderação; não foi realizado teste sistemático de payload em páginas. |
| Uploads | PARTIAL | Multipart tem limites 10/11 MB; validação/processamento de imagens e evidências existe. Nenhum arquivo malicioso/edge case foi enviado. |
| Exposição de segredos/PII | PARTIAL | Segredos de ambiente ignorados pelo Git e não foram copiados ao relatório. Não foi feito histórico completo de credenciais nem revisão de logs em produção. |
| Rate limiting | PARTIAL | Há limitadores para autenticação/assistente e documentação Railway; não houve teste de bloqueio/contorno. |
| Pagamentos | NOT TESTED | Nenhum checkout real ou sandbox iniciado; webhook Stripe não foi assinado/executado. |
| Corridas/duplicidade | PARTIAL | Código de candidatura contém lock pessimista e há testes de integração existentes; teste concorrente PostgreSQL não executado. |
| Acesso a ONG inativa | NOT TESTED | Sem matriz de status/relação e requisições autenticadas. |

Não foi encontrada evidência runtime de bypass, IDOR ou manipulação de pagamento. Isso não deve ser lido como ausência desses problemas: esses controles permanecem não testados em ambiente autorizado e isolado.

## 7. Frontend, responsividade e acessibilidade

**Status geral: NOT TESTED em navegador.** O servidor local não estava acessível; não foram capturadas páginas nem executadas ações de UI. Portanto, não há conclusão válida sobre overflow, modais, imagens quebradas, console, requests, tema ou carregamento infinito.

| Viewport | Status | Observação |
|---:|---|---|
| 320px | NOT TESTED | Nenhum navegador/runtime. |
| 360px | NOT TESTED | Nenhum navegador/runtime. |
| 390px | NOT TESTED | Nenhum navegador/runtime. |
| 430px | NOT TESTED | Nenhum navegador/runtime. |
| 768px | NOT TESTED | Nenhum navegador/runtime. |
| 1024px | NOT TESTED | Nenhum navegador/runtime. |
| 1366px | NOT TESTED | Nenhum navegador/runtime. |
| 1920px | NOT TESTED | Nenhum navegador/runtime. |

A inspeção estática encontrou regras `:focus-visible`, atributos `aria-live` e componentes semânticos em áreas específicas, além de CSS responsivo em alguns módulos. Isso é evidência de implementação, não uma auditoria WCAG. Tema claro/escuro/alto contraste, escala 80–150%, teclado, contraste calculado, leitor de tela e VLibras ficaram **NOT TESTED**. Não há resultado automatizado de axe/Lighthouse.

## 8. Desempenho e capacidade

| Item | Status | Evidência/limite |
|---|---|---|
| Endpoints lentos/latência | NOT TESTED | Sem tracing ou runtime. |
| N+1 e volume de queries | NOT TESTED | Sem profiling de Hibernate/SQL; Open Session in View está desligado. |
| Índices de banco | NOT TESTED | Não foi consultado o catálogo PostgreSQL; schema sem conexão. |
| Requests frontend desnecessários | NOT TESTED | Sem captura de rede no navegador. |
| Tamanho de JS/CSS | PARTIAL | Arquivos servidos como estáticos; bundle analysis não aplicado e não há pipeline de minificação declarado no repositório. |
| Otimização de imagens | PARTIAL | Existe processamento de upload; inventário de ativos e payloads não foi medido. |
| Memória/connection pool | PARTIAL | Pool Hikari máximo configurado como 4 (`application.properties:7`); consumo e saturação não medidos. |
| Dependências externas | PARTIAL | Stripe, SMS, Resend, Supabase, CNPJá, geocodificação e provedores AI aparecem na configuração/código; falha/timeout remoto não foi simulado. |
| Concorrência/gargalos | PARTIAL | Há locking em candidatura; throughput e corrida de outros módulos não medidos. |
| Stress/carga | NOT TESTED | Nenhum teste de carga realizado, conforme restrição. |

Uma fase posterior deve usar staging descartável, massa isolada, limites graduais de concorrência, monitoramento de pool/CPU/memória/latência e interrupção automática por erro; não executar carga na produção.

## 9. Readiness e recomendação

- **Prontidão de produção:** **não comprovada**. A correção de contexto confirma que Supabase compartilhado é deliberado para desenvolvimento; isso não verifica perfil/flag RBAC, contas administrativas ou filas do Railway.
- **Prontidão para exposição escolar:** **NO-GO para considerar o lote 01 publicado e validado**. O site publicado ainda contém JavaScript anterior às correções de busca/Sophie. Uma demonstração pública somente de leitura pode continuar tecnicamente possível, mas não prova o lote corrigido. Não prometer fluxo completo de doações nem operação autenticada/admin; a campanha examinada não tinha checkout habilitado e faltam contas dedicadas. O painel anônimo permanece protegido.
- As correções do lote 01 foram aplicadas somente nos arquivos listados no adendo; este relatório registra os resultados e limitações. Nenhum deploy foi feito.

### Ordem recomendada de correção/validação

1. Atualizar a instância local 8080 em lugar da JVM atual somente após identificar o serviço e confirmar workers/integrações; não iniciar segunda instância.
2. Validar em preview autorizado o mapeamento da rota aposentada, o bundle atualizado, console/rede, busca nos quatro catálogos e ícone Sophie.
3. Preparar os 10 perfis dedicados e fixtures isoladas deste plano; executar o agregado de duração em fixture descartável e manter a regressão de registro de ONG coberta.
4. Confirmar a conexão Stripe sandbox das campanhas que devem aceitar contribuição (PA-AUD-008); não usar pagamento real.
5. Verificar no Railway a flag RBAC e as atribuições/perfis antes de usar recursos administrativos (PA-AUD-002).
6. Executar a matriz autenticada somente após configurar destino controlado para e-mail/SMS, CNPJá, Storage e IA.
7. Completar testes de leitor de tela, contraste, VLibras, localização atual e performance; eventual carga deve ficar em staging.

### Testes que não puderam ser realizados

- Fluxos autenticados de ponta a ponta: não havia credenciais de contas de teste dedicadas; nenhum cadastro/login foi submetido.
- PostgreSQL, testes `@SpringBootTest`, testes de integração, OAuth/refresh e concorrência: não executados nesta fase; uma instância Java já ocupava `localhost:8080`, e workers/filas externos impediam iniciar outra com segurança.
- Painel e configuração efetiva de Vercel/Railway/Supabase: sem acesso ao ambiente hospedado.
- Email, SMS, CNPJá, mapas/geocodificação, IA, storage, Stripe checkout/webhook: sem simulação isolada e sem chamadas externas.
- Screen reader, contraste WCAG calculado, VLibras com consentimento/uso de tradução e localização atual: não completados; viewport/console/rede foram verificados apenas nos fluxos indicados na Fase 2.
- Carga, DAST/fuzzing e análise de dependências: fora do conjunto executado; carga de produção não foi realizada.

## 10. Atualização funcional de navegador — 27/11/2026

### Reavaliação de PA-AUD-001 e decisão sobre instância local

O usuário confirmou que o Supabase compartilhado é intencionalmente o banco de desenvolvimento nesta fase. **PA-AUD-001 foi reclassificado como “não é issue”**; não se recomenda separar a conexão por causa daquele achado.

Não iniciei backend local: já havia um processo Java escutando em `localhost:8080`, e iniciar outro sem coordenar workers não foi seguro. O código prevê coordenação por locks em algumas filas, mas uma segunda instância ainda pode executar jobs sobre o mesmo banco: `AdminAuthDeliveryWorker` consome outbox de mensagens, os workers de verificação consultam filas Gemini, e jobs de retenção apagam conteúdo/rascunhos vencidos. As flags correspondentes estavam habilitadas no `.env` local; assim, não foi possível excluir envio de e-mail ou chamadas externas indesejadas. Evidências: `AplicacaoOscApplication.java:9`, `AdminAuthDeliveryWorker.java:13-15,48-57`, `VerificacaoAnaliseWorker.java:13-34`, `SupportConversationRetentionJob.java:15-41` e `SupportVolunteerActionRetentionJob.java:28-36`.

Usei `https://www.portoajuda.com.br` para verificações públicas GET, sem login, submissão, pagamento, denúncia ou gravação. Não alterei registros, nem aceitei o consentimento de telemetria do widget VLibras.

### Resultados executados

| Área | Resultado observado | Status |
|---|---|---|
| Navegação pública | 12 das 13 rotas verificadas retornaram HTTP 200 (`/`, `/sobre`, `/iniciativas`, `/apoie`, `/contato`, `/login`, `/catalogo`, `/oscs`, `/proximidade`, `/ong-profile`, `/cadastro-osc`, `/admin`). `/contribuicao` retornou 404. Os caminhos públicos `/pages/contribuicao` e `/pages/contribuicao.html` também retornaram 404. | PARTIAL |
| Home/feed | ONGs, publicações, vagas e campanhas foram carregadas. O primeiro estado mostra placeholders “Carregando”; após aproximadamente 1–2 s os feeds aparecem. | PARTIAL |
| Busca pública | “Casa da Esperança” e “casa da esperanca” encontraram a mesma ONG. Termo com hífen/vírgula e termo com espaços internos repetidos não encontraram o mesmo resultado. | PARTIAL |
| Localização manual | Informei “Santos” e UF “São Paulo”; o filtro de 10 km foi aplicado e a página indicou que a posição não foi armazenada. | PASS (um caso) |
| Mapa | Rota de proximidade exibiu tiles Leaflet/OpenStreetMap, lista e marcadores para 7 ONGs. Distâncias ficaram “indisponíveis” sem localização atual do usuário. | PARTIAL |
| Perfil público da ONG | Perfil carregou; as abas Informações, Publicações, Voluntariado e Vaquinhas alternaram. Endpoint de gestão da ONG respondeu 401 anonimamente e não expôs controles administrativos visíveis. | PARTIAL |
| Voluntariado público | Catálogo mostrou 3 oportunidades e o detalhe abriu com requisitos, vagas e datas. Não cliquei em “Quero participar”. | PARTIAL |
| Doações públicas | Catálogo exibiu 5 campanhas e o detalhe abriu. Na campanha examinada, o status informou que a ONG não tem conta Stripe conectada e o checkout está desativado. Nenhum checkout/pagamento foi iniciado. | PARTIAL |
| Administração anônima | `/admin` retornou a página estática, mostrou “Autenticação necessária” e não carregou indicadores. `GET /admin/auth/session` respondeu 401, conforme esperado sem sessão. | PASS (bloqueio anônimo) |
| Responsividade | Medi `scrollWidth` em 320, 360, 390, 430, 768, 1024, 1366 e 1920 px em home, catálogo de doações, proximidade, login e admin: **40 medições, nenhuma largura horizontal excedente**. | PASS (overflow) |
| Acessibilidade | Painel abriu; fonte passou de 100% para 110% e foi restaurada. Tema e alto contraste foram alternados e revertidos. VLibras carregou o widget e exibiu pedido de consentimento; não aceitei. Não houve verificação WCAG/contraste calculado nem teste com leitor de tela. | PARTIAL |
| Console/rede | O recurso `/assets/voz-icon.png` retornou 404. Chamadas anônimas a preferências/sessão e gestão retornaram 401; as páginas públicas continuaram funcionando. O widget VLibras registrou avisos de Permissions-Policy para sensores; não foi observada exceção JavaScript não tratada nas páginas percorridas. | PARTIAL |

Os 401 de sessão/preferências e de gestão protegida são respostas esperadas em navegação anônima; não foram registrados como falhas funcionais por si só. As requisições `ERR_ABORTED` durante navegações foram canceladas pela troca de página, não tratadas como indisponibilidade do servidor.

### Testes automatizados anteriormente reprovados — reprodução nesta fase

Executei apenas os dois testes indicados, sem alterar os testes nem o código:

- **2 executados, 0 passaram, 2 falharam.**
- `tests/frontend/candidaturas.test.cjs:192-200`: exige literalmente `totalMinutes += participantMinutes`; implementação atual usa `BigDecimal` e `totalHours.add(participantHours)` em `CandidaturaVoluntariadoService.java:193-243`. O teste falha por regex antiga; não demonstra falha do cálculo em runtime.
- `tests/frontend/profile-regressions.test.cjs:23-40`: exige CSS numa forma exata sem espaços; o seletor equivalente existe como `.moderation-profile__organizations>summary` em `public/styles/perfil.css:1118-1135`. O teste falha por formatação; não demonstra falha visual.

As contagens da suíte anterior permanecem: frontend 230/232 aprovados e os 37 testes unitários backend selecionados aprovados. Nesta fase, não rodei as suítes completas nem os testes que conectam a Spring/PostgreSQL.

### Issues novos desta fase

#### PA-AUD-006 — Rota legada `/contribuicao` aponta para página vazia

- **Reavaliação no lote 01:** a rota foi confirmada como obsoleta, não como uma página pública pretendida. O arquivo era um placeholder de 52 bytes sem conteúdo funcional, criado originalmente vazio; não há links de navegação atuais para `/contribuicao`. Doações são apresentadas pelo catálogo em `/catalogo?categoria=doacoes`, e o apoio institucional por `/apoie`.
- **Correção aplicada:** removidos o rewrite Vercel e o mapeamento Spring da rota antiga; removido o placeholder vazio. Um teste de contrato verifica a ausência da rota e a permanência do link canônico para campanhas.
- **Arquivos:** `vercel.json`, `backend/src/main/java/com/portoajuda/aplicacao_osc/controller/PageController.java`, `public/pages/contribuicao.html` (removido), `tests/frontend/catalog-donations.test.cjs`.
- **Validação:** inspeção estática e teste automatizado passaram. Não houve deploy; o comportamento das versões hospedadas após publicação está pendente. Nenhum redirect ou página duplicada foi criado.

#### PA-AUD-007 — Busca não literal ignora pontuação e espaços equivalentes

- **Reavaliação no lote 01:** falha reproduzida na busca de ONG também afetava as categorias que usam o mesmo filtro do catálogo: publicações, voluntariado e doações.
- **Correção aplicada:** `catalogo.js` reutiliza utilitário compartilhado para normalizar consulta e cada campo pesquisável: caixa, diacríticos, pontuação, espaços repetidos e bordas. Correspondência sem espaços é permitida para consultas longas, dentro de um único campo, para limitar falsos positivos. Filtros de categoria/localização e ordenação/recomendação permanecem no fluxo existente.
- **Arquivos:** `public/components/proximity-filter.js`, `public/components/catalogo.js`, novo `tests/frontend/catalog-search.test.cjs`.
- **Cobertura:** as seis variações solicitadas para “Casa da Esperança” foram testadas para ONG, publicação, vaga e campanha sintéticas; também foram testados casos que devem continuar sem correspondência. A integração do catálogo com o matcher comum foi verificada. Suíte frontend completa: 237/237 aprovada.
- **Limite:** busca pós-correção não foi exercitada em site atualizado; deployment/runtime pendente.

#### PA-AUD-008 — Checkout indisponível na campanha consultada

- **Status/severidade:** PARTIAL observado; **P2 — Médio** para a campanha verificada.
- **Funcionalidade afetada:** doação a campanha pública.
- **Arquivos e linhas:** `public/components/campaign-donation-dialog.js:137-144`; disponibilidade e conexão Stripe são retornadas pelo backend.
- **Reprodução:** `/catalogo?categoria=doacoes` → abrir “Pequenos estudantes, grandes sonhos” → aguardar consulta de disponibilidade.
- **Esperado:** campanhas apresentadas como aptas a receber doações oferecem checkout de teste/sandbox ou identificam claramente que a campanha não aceita pagamentos.
- **Observado:** o modal informa que a ONG não tem conta Stripe conectada e que o checkout está desativado. Nenhum checkout foi aberto.
- **Evidência técnica:** resposta visível no status do modal; a interface consulta `/donation-campaigns/{id}/payment-availability` e oculta/desabilita a cotação conforme a resposta.
- **Causa provável:** conta Stripe da ONG não conectada ao ambiente consultado; não há evidência de defeito no gateway.
- **Correção recomendada:** confirmar a prontidão de pagamento da campanha/conta e manter a indisponibilidade explícita enquanto não houver conexão sandbox autorizada.
- **Esforço:** depende de configuração/conta; não estimável por código apenas. **Risco de regressão:** habilitar conta live por engano ou testar cobrança real.

#### PA-AUD-009 — Recurso oculto de voz responde 404

- **Reavaliação no lote 01:** a única referência de aplicação a `voz-icon.png` era uma imagem oculta no markup do assistente; o arquivo não existe. O componente já renderiza um SVG local como ícone visível.
- **Correção aplicada:** removida somente a referência à imagem ausente, mantendo o SVG e a funcionalidade do assistente.
- **Arquivos:** `public/components/support-assistant.js`, `tests/frontend/support-assistant.test.cjs`.
- **Validação:** teste automatizado confirma que não há referência ao PNG e que o fallback SVG permanece. Suíte frontend completa: 237/237 aprovada. Requisição de rede pós-deploy pendente.

### Limites da auditoria funcional

Não havia credenciais de contas de teste dedicadas. Por isso cadastro/login, confirmação e recuperação de e-mail, preferências autenticadas, gestão de ONG/publicações, candidaturas/cancelamentos/decisões, criação de campanhas, moderação, RBAC por perfil, Sophie com contexto/ações, doação sandbox/webhook e denúncia foram marcados **NOT TESTED**. Não enviei e-mail/SMS, não aceitei telemetria VLibras, não submeti dados a formulário e não usei geolocalização simulada. Os oito viewports foram medidos nas cinco rotas listadas na tabela; outras páginas não tiveram inspeção visual completa em cada largura.

## 11. Lote de correções 01 — 28/11/2026

Este adendo atualiza os resultados dos itens PA-AUD-006, PA-AUD-007 e PA-AUD-009, e investiga as duas falhas antigas de teste. As alterações foram limitadas às rotas, busca, ícone Sophie, cálculo de duração e respectivos testes. Não houve inicialização do backend, conexão ou escrita em banco, migração, deploy, pagamento, envio externo ou alteração de configuração de ambiente.

### Duração de voluntariado e testes antigos

- `tests/frontend/candidaturas.test.cjs`: a expectativa anterior comparava texto-fonte e exigia uma expressão de acumulação que não era contrato de negócio. Foi substituída por asserções de comportamento sobre duração decimal: 5 minutos são codificados como `0,08` hora e voltam a `00:05`.
- `tests/frontend/profile-regressions.test.cjs`: a expectativa anterior dependia da formatação literal do CSS. Agora lê as declarações efetivas do seletor do acordeão e verifica layout, altura mínima, cursor, quebra de texto e foco visível. O CSS não foi alterado neste lote.
- A investigação numérica encontrou um erro real no agregado: somar cinco registros arredondados de `0,02` hora produzia `0,10` hora (seis minutos), embora cada registro representasse um minuto. O serviço agora converte cada duração persistida para minutos inteiros, soma minutos e codifica o total uma única vez; cinco minutos resultam em `0,08` hora. Durações menores que um minuto e valores não representáveis são rejeitados. O teste unitário do serviço cobre os cinco participantes e confirma duração individual e total.
- Alterados apenas o serviço de conclusão e seus testes já modificados no workspace, preservando o registro de cada participante e o formato decimal da API. Nenhum schema/migração foi alterado.

### Validação automatizada deste lote

| Conjunto | Resultado | Limite |
|---|---:|---|
| `node --test tests/frontend/*.test.cjs` | **237 executados; 237 passaram; 0 falharam; 0 ignorados** | Suíte frontend local, sem navegador real ou API/backend. |
| Maven `CandidaturaVoluntariadoServiceTest,VolunteerDurationTest` | **34 executados; 34 passaram; 0 falharam; 0 ignorados** | Testes unitários/mock; sem contexto Spring, banco ou migração. |
| Maven `OscServiceCreateTest,OscPersistenciaServiceTest` | **25 executados; 25 passaram; 0 falharam; 0 ignorados** | Regressão focada do registro/persistência de ONG via Mockito; sem banco. |
| Soma dos conjuntos acima | **296 execuções; 296 passaram; 0 falharam; 0 ignorados** | Os conjuntos Maven são distintos; o total não equivale a teste integrado ou produção. |

Os testes frontend completos verificaram as variações de consulta, filtros existentes, destino canônico de doações, ausência da rota obsoleta, ausência do recurso PNG e fallback SVG, contrato visual do acordeão e conversão decimal. Os testes Maven focalizados verificaram o agregado de duração e regressões do serviço de registro de ONG.

### Validação runtime pendente

Não foram executados servidor local, site hospedado atualizado, navegador com a nova versão, chamadas de rede pós-correção ou implantação. Portanto, roteamento da rota retirada em Vercel/Spring, resultados de busca no backend real, ausência de 404 de rede para o ícone e fluxo visual de produção ainda dependem de publicação e verificação autorizadas. Os testes executados são evidência de código/testes locais, não de runtime hospedado.

### Riscos e próximos passos

1. Em ambiente de preview, confirmar que `/contribuicao` retorna 404 intencional sem apresentar página vazia e que os links de doação permanecem no catálogo.
2. Usar dataset isolado em preview para validar as seis consultas em cada categoria, em conjunto com filtros de causa/localização e ordenação de recomendações.
3. Verificar a UI do assistente e a aba de rede para confirmar que não há GET de `voz-icon.png` e que o SVG está visível.
4. Exercitar a conclusão de voluntariado em ambiente de teste com casos de 1 minuto, decimais, total zero/subminuto e limites; não executar contra registros existentes.
5. Manter a confirmação de conta Stripe sandbox e a validação autenticada/admin como pendências separadas. Este lote não alterou checkout ou regras de pagamento.

### Estado do checklist após o lote

| Item | Estado após este lote |
|---|---|
| PA-AUD-001 — Supabase de desenvolvimento compartilhado | Reclassificado como configuração intencional conforme esclarecimento do usuário; não é defeito. |
| PA-AUD-002 — RBAC administrativo de produção | Continua não verificável sem configuração/acesso de produção; nenhuma alteração. |
| PA-AUD-003 — agregado de duração e expectativa antiga | Teste frágil corrigido e erro de arredondamento agregado corrigido; unitários passam. Runtime pendente. |
| PA-AUD-004 — CSS/expectativa do acordeão | Teste agora verifica declarações CSS efetivas; CSS sem alteração. Visual runtime pós-correção não aplicável, navegador não repetido. |
| PA-AUD-006 — `/contribuicao` | Confirmada rota obsoleta; stub e mappings removidos do checkout. Publicação pendente. |
| PA-AUD-007 — busca não literal | Matcher normalizado compartilhado aplicado às quatro categorias e coberto por testes; runtime/deploy pendente. |
| PA-AUD-008 — Stripe indisponível na campanha examinada | Continua pendente de conta/ambiente sandbox; integração não foi alterada. |
| PA-AUD-009 — PNG de voz ausente | Referência removida; fallback SVG coberto por teste; rede hospedada pendente. |

## 12. Referências do repositório

- `backend/CONFIGURACAO.md` — banco, Railway, local, auth e operações.
- `backend/src/main/resources/application.properties` — propriedades Spring e flags.
- `backend/src/main/java/com/portoajuda/aplicacao_osc/segurity/SecurityConfiguration.java` — CSRF e autorização HTTP.
- `backend/src/main/java/com/portoajuda/aplicacao_osc/segurity/CorsConfig.java` — allowlist CORS.
- `public/components/modoBack.js` — seleção da API no frontend.
- `vercel.json` — rewrites e diretório de saída.
- `tests/frontend/candidaturas.test.cjs` e `tests/frontend/profile-regressions.test.cjs` — duas falhas reproduzidas.

## 13. Revisão final do lote 01 e validação runtime — 28/11/2026

### Revisão do diff e limites de atribuição

- **Diff agregado do workspace não está limitado ao lote 01.** `git diff --stat` mostrou 50 arquivos rastreados alterados (2.049 inserções e 294 remoções), além de muitos arquivos não rastreados. Há mudanças de outras frentes, como relatório/PDF de perfil, edição de imagem, moderação, taxonomia/SQL manual e UI de perfil. O workspace já estava sujo antes do lote; não foi feito reset nem limpeza. Sem um snapshot/commit antes do lote, não é possível atribuir linha a linha todo o diff agregado.
- Também permanecem no diff agregado alterações preexistentes fora deste lote dentro de testes que foram tocados parcialmente, por exemplo a expectativa de disponibilidade da aba “registro” em `tests/frontend/profile-regressions.test.cjs` e testes de certificados/candidaturas em `tests/frontend/candidaturas.test.cjs`. Elas não foram revertidas ou reclassificadas como parte do lote; seu contexto vem do estado local anterior e não foi alterado nesta validação.
- **Escopo atribuível ao lote 01:** remoção do rewrite/forward e placeholder de `/contribuicao`; matcher de busca compartilhado e testes; retirada da referência ao PNG de Sophie; soma dos minutos no fechamento do voluntariado e teste de regressão; substituição das duas expectativas textuais frágeis. Não foram alteradas conexão de banco, configuração de ambiente, schema, migrações, integração Stripe ou CSS.
- **Cadastro de ONG:** o patch em `OscService.java` e suas alterações locais não foram tocados neste lote. A validação anterior reportou 25 testes focados de persistência/criação de ONG passando. Isso não equivale a teste de integração no Supabase.
- **Rota de contribuição:** não há hyperlink público nem mapping Spring/Vercel ativo para `/contribuicao`. O `SecurityConfiguration` ainda inclui o caminho na allowlist pública; isso não cria uma página nem um handler, e o GET local retorna o 404 intencional. Os links de apoio/doação observados usam `/apoie` e `/catalogo?categoria=doacoes`.
- **Busca/ranking:** o catálogo passa arrays de campos para o matcher. A ordem/recomendação mantém o caminho existente; a impressão digital da recomendação ainda normaliza o termo com `norm`, então mudanças de pontuação/espaçamento não criam novas identidades de ordem. O matcher reduz falsos positivos no fallback sem espaços ao exigir consulta não separada de pelo menos oito caracteres e comparar dentro de um campo. A correspondência de frase continua permitindo cruzamento entre campos adjacentes já concatenados para manter o contrato anterior; convém manter casos de fronteira campo-a-campo nos testes.
- **Duração:** os participantes continuam armazenados no formato decimal de duas casas; cada valor é arredondado como antes e convertido em minutos com `HALF_UP`; o agregado novo soma minutos inteiros e é reencodado para horas com duas casas. Exemplo: cinco participantes com `0,02 h` cada resultam em 5 min e total `0,08 h`, não `0,10 h`. O teto é verificado antes da soma. O valor `0,01 h` representa 1 minuto após arredondamento; `0,00 h` após arredondar é recusado. A precisão da API não representa segundos/subminutos, portanto não se deve interpretar esses valores como precisão contínua.
- **Histórico:** não foi lida nem alterada nenhuma linha histórica. Os totais antigos já persistidos em `vaga.horasTotaisRealizadas` podem ter sido acumulados pelo algoritmo anterior e permanecer diferentes da soma atual, feita a partir de minutos por participante. A consulta de dashboard usa `sum(round(horas_realizadas * 60))`, enquanto a vaga guarda um total histórico agregado; comparações entre essas fontes podem revelar diferença. Nenhuma migração, reescrita ou reconciliação foi executada. O teste futuro deve primeiro comparar ambos em leitura, sem correção automática.
- **Acordeão:** a asserção agora lê declarações CSS do seletor e foco visível; não houve mudança de CSS neste lote. O teste não substitui observação visual autenticada em desktop/mobile.

### Evidência runtime observada

| Verificação | Resultado observado | Limite |
|---|---|---|
| JVM em `localhost:8080` | Havia listener Java PID 33156, iniciado em **26/11/2026 18:12**, antes do lote de 28/11. Não iniciei outra instância. | O processo/backend não foi comprovado como compilado com o serviço alterado; não usar essa JVM para concluir o teste do agregado. |
| Frontend local | GET local de `catalogo.js` e `proximity-filter.js` continha `corresponderTextoBusca`; `support-assistant.js` não continha `voz-icon.png`. Isso comprova que os recursos estáticos locais lidos vêm da cópia atual do lote. | Não comprova a versão do bytecode Java em execução. |
| Busca local — ONGs | As sete consultas (termo exato, minúsculas sem acento, caixa alta, pontuação, espaços repetidos, sem espaços e diacríticos alterados) mostraram a mesma ONG **Casa da Esperança**, 1 resultado. | Dataset público carregado localmente; somente leitura. |
| Busca local — publicações | As mesmas sete consultas mostraram **“Corrida da Esperança reúne 2.500 participantes e transforma passos em solidariedade”**, 1 resultado. | Somente leitura; não valida ordenações alternativas. |
| Busca local — voluntariado | As mesmas sete consultas mostraram **“seja um voluntário do brechó da CES!”**, 1 resultado. | Somente leitura. |
| Busca local — doações | As mesmas sete consultas mostraram **“Doador Padrinho Esperança”**, 1 resultado. | Somente leitura; nenhum modal de checkout aberto. |
| Filtro de causa | Em ONGs, “Saúde” combinado com o formulário resultou em 3 itens de 7; limpar o filtro restaurou 7. | Um valor/categoria, somente leitura. |
| Filtro de localização | No catálogo de voluntariado, endereço manual “Santos” resultou em 3/3 vagas e a mensagem informou filtro por cidade; não houve chamada a `/geocoding/location`. | Não cobre distâncias/coordenação para ONGs. Esse caminho local de voluntariado não depende do geocodificador externo. |
| Sophie | Abri e fechei o painel local por teclado. O painel abriu, o SVG local estava presente e nenhum `img` de `voz-icon.png` apareceu no DOM. A tentativa anônima de leitura de conversas recebeu 401; não enviei mensagem, não criei conversa e não houve chamada ao PNG no código carregado. | Os 401 anônimos de sessão/preferências/conversas geram erros de recurso no console; são respostas de autenticação esperadas, não exceções JavaScript não tratadas. A inspeção não foi feita em produção com o bundle antigo. |
| Links internos públicos locais | 18 destinos `<a>` internos extraídos da home (rotas públicas, perfis, cadastro e quatro catálogos) retornaram HTTP 200. Nenhum era `/contribuicao`. | Checagem GET; não acionou formulários nem ações de conteúdo. |
| Rota removida local | `GET /contribuicao` retornou 404. | Resultado esperado para a rota obsoleta. |
| Site publicado | `/components/catalogo.js` e `/components/proximity-filter.js` responderam 200, mas não contêm o marcador do novo matcher; o script publicado ainda referencia `voz-icon.png`; `/contribuicao` respondeu 404. | Prova que a versão hospedada ainda não contém o lote 01. Não testei interações no site publicado, pois não validariam as alterações locais. |
| Duração e acordeão autenticados | Não executados em runtime. A rota `/perfil` pode servir HTML, mas o navegador não tinha sessão/conta de teste; o acordeão dependente de dados e a agregação backend não puderam ser vistos. | Requer contas/dados isolados e backend atualizado. |

Os `401` registrados durante a navegação anônima correspondem a endpoints de sessão/preferências e ao histórico protegido da Sophie. Não foram submetidas mutações. O teste da localização manual de ONG foi omitido nesta rodada para evitar nova chamada a geocodificação externa; a auditoria da Fase 2 já havia verificado um caso de localização manual no site. Nenhuma viewport visual autenticada foi registrada nesta fase.

### Readiness do lote

**NO-GO para afirmar que o lote 01 está implantado ou validado em ambiente de preview.** Os testes automatizados anteriores continuam reportados como 237 frontend, 34 de voluntariado/duração e 25 de registro/persistência de ONG aprovados (296/296); a checagem de navegador atual confirma o frontend local para busca, filtros exercitados e Sophie. Porém, a JVM não pode ser identificada como backend corrigido e o site público está explicitamente no bundle anterior. A rota retirada já retorna o 404 intencional. Para avançar, o desenvolvedor deve atualizar a instância 8080 existente em lugar de iniciar outra, comprovar o artifact/versão e verificar num preview seguro. Não fazer deploy sem autorização explícita.

## 14. Preparação de auditoria autenticada

### Contas mínimas e permissões

Recomendo **10 contas dedicadas distintas** para testar cada perfil sem combinar permissões e mascarar falhas de isolamento:

| Alias de teste | Papel isolado |
|---|---|
| `PA-USER` | Usuário comum sem vínculo com ONG. |
| `PA-NGO-MEMBER` | `MEMBRO` em ONG fixture. |
| `PA-NGO-EDITOR` | `EDITOR` em ONG fixture. |
| `PA-NGO-ADMIN` | `ADMINISTRADOR` em ONG fixture. |
| `PA-NGO-CREATOR` | `CRIADOR` em ONG fixture. |
| `PA-ADMIN-AUDITOR` | Plataforma `AUDITOR`. |
| `PA-ADMIN-MODERATOR` | Plataforma `MODERATOR`. |
| `PA-ADMIN-PLATFORM` | Plataforma `PLATFORM_ADMIN`. |
| `PA-ADMIN-SUPER` | Plataforma `SUPER_ADMIN`. |
| `PA-USER-SUSPENDED` | Usuário dedicado já suspenso para testar bloqueios e apelação. |

As permissões administrativas são perfis exclusivos no catálogo: o serviço só permite uma atribuição ativa por usuário. Além disso, os quatro perfis não são intercambiáveis: auditor lê dados globais sem moderar; moderador trata conteúdo/relatos e não recebe `USER_SUSPEND`/`ADMIN_MANAGE`; administrador de plataforma recebe permissões delimitadas de suspensão, verificação, conteúdo, relatos e apelações, mas não `ADMIN_MANAGE`; `SUPER_ADMIN` tem o catálogo completo. Use uma conta distinta por perfil. Uma **11ª conta superadministradora reserva** é necessária se a matriz for testar transferência/revogação/garantia do último `SUPER_ADMIN`; nunca testar remoção da única atribuição superadministrativa elegível.

Os quatro usuários de plataforma precisam ter conta ativa, `ROLE_ADMIN`, e-mail verificado, telefone brasileiro verificado e acesso controlado a ambos os fatores. O fluxo administrativo usa e-mail e SMS quando `ADMIN_SMS_VERIFICATION_ENABLED=true` (padrão local do arquivo); `ADMIN_AUTH_SANDBOX_CODE_ACCESS_ENABLED` está configurado por padrão como falso. A atribuição RBAC exige enforcement ligado e motivo para alterações. `AdminAssignmentService` também revoga sessões privilegiadas quando uma atribuição muda. Não foi confirmada a configuração efetiva de produção.

### Fixtures necessárias

- Duas ONGs de teste, com identificadores exclusivos autorizados: uma ativa/verificada e uma inativa ou em revisão. Não usar registros reais existentes.
- Na ONG ativa: quatro vínculos de teste com os papéis acima; perfil/causas/endereço sintéticos; publicações pública, rascunho e moderada; vaga futura aberta com vagas disponíveis e uma fixture encerrada; campanha ativa e campanha inativa/atingida; imagem/documentos de amostra sem rosto, assinatura ou dado pessoal.
- Candidaturas controladas: uma pendente, uma aprovada, uma recusada e uma fixture em capacidade cheia; uma conclusão com minutos decimais para validar o total, sempre criada e removida/encerrada dentro da massa de teste autorizada.
- Fila de moderação com relato sobre conteúdo próprio de teste, estado pendente/atribuído e um caso com histórico de penalidade/apelação. Não relatar nem sancionar usuários/ONGs reais.
- Atribuições administrativas para os quatro aliases. O RBAC de teste deve preservar sempre uma atribuição `SUPER_ADMIN` elegível.
- Candidatos de pagamento exclusivamente Stripe test mode, endpoint/webhook de sandbox e campanhas próprias da fixture. Nenhuma chave live.

### Identificadores e dados pessoais

`RequestUsuarioDTO` valida CPF por formato e dígitos verificadores, unicidade e data de nascimento; o serviço limita idade a 16–120 anos. A ONG armazena CNPJ único, e `Cnpj` verifica os dígitos verificadores (inclui o formato alfanumérico atual); o cadastro também consulta CNPJá, cuja resposta exige correspondência, situação ativa, pelo menos um ano de abertura e natureza jurídica aceita. **Não gerar CPF/CNPJ válido, nem usar identificador de terceiros.** O desenvolvedor deve fornecer identificadores reservados por um fixture autorizado ou um stub de validação exclusivamente de teste. Não usar documentos reais; arquivos de teste precisam ser claramente sintéticos e sem informação identificável.

E-mail de registro/recuperação usa o serviço Resend; autenticação administrativa pode enviar códigos para e-mail e SMS Mais. O cadastro de ONG consulta CNPJá, geocodificação e Supabase Storage; Sophie pode chamar Gemini; fotos/documentos também podem gravar Storage. O checkout usa Stripe. Antes da matriz, o desenvolvedor deve prover caixa de captura de e-mail, número/SMS sandbox sob controle da equipe, stub/credencial de teste para CNPJá/geocoding/IA e bucket/namespace de Storage dedicado. O teste administrativo não deve usar a configuração padrão se ela puder entregar SMS a número real.

### Limpeza segura

Nenhuma conta ou registro foi criado nesta fase. Para uma execução futura: usar somente massa descartável já provisionada ou fixture isolada explicitamente autorizada; prefixar todos os artefatos com identificador de execução; registrar IDs de cada criação; revisar a lista de exclusão antes de qualquer limpeza; remover apenas artefatos criados por aquela execução por chave exata, além de objetos no prefixo de teste. Não executar `DELETE` amplo, SQL manual ou limpeza em massa no Supabase compartilhado. Preservar registros de auditoria administrativa se a aplicação exigir trilha imutável. Cancelar apenas objetos Stripe de test mode criados pelo próprio teste. Nunca reutilizar/remover usuários e ONGs existentes.

## 15. Matriz proposta de testes autenticados

`P1` indica bloqueio de segurança/fluxo essencial; `P2`, comportamento relevante de conta ou operação; `P3`, verificação complementar. A coluna “escrita/efeitos” descreve o que ocorreria numa execução futura; **nenhuma linha foi executada nesta fase**.

| ID | Conta/papel | Pré-condições | Passos e resultado esperado | Escrita e efeitos externos possíveis | Prioridade e limpeza |
|---|---|---|---|---|---|
| AUTH-01 | Não autenticado → `PA-USER` | Ambiente fixture; e-mail de captura; CPF exclusivo fornecido por fixture autorizado; data sintética dentro da faixa 16–120; senha de teste. | Enviar cadastro, conferir validações de campos/idade/CPF duplicado e receber estado pendente; evitar preencher cadastro com pessoa real. | Cria usuário/challenge/outbox; pode enviar e-mail. | P1; apagar apenas a conta/challenge desta execução após revisar IDs. |
| AUTH-02 | `PA-USER` | Conta de teste pendente e link/token no inbox sink. | Confirmar token válido uma vez; testar expirado/reutilizado em outra fixture; resultado esperado é verificação única e feedback controlado. | Atualiza verificação/token; e-mail somente no sink. | P1; invalidar token e limpar estado do usuário fixture. |
| AUTH-03 | `PA-USER` | Conta verificada e caixa de captura. | Solicitar recuperação, usar token controlado, trocar senha e testar senha antiga; repetir alteração autenticada e revogação de sessão. | Grava token/senha e revoga sessões; pode enviar e-mail. | P1; remover challenges e sessão da conta criada para teste. |
| AUTH-04 | `PA-USER` | Sessão de teste ativa. | Alterar perfil e preferências sintéticas; reler, validar persistência e acesso próprio, sem consultar outro usuário. | Atualiza perfil/preferências. | P2; restaurar só os valores previamente registrados da fixture ou descartá-la. |
| NGO-01 | `PA-NGO-CREATOR` | Conta verificada; CNPJ oficialmente reservado de teste; evidências sintéticas; CNPJá/Storage isolados. | Registrar ONG, verificar validação e submeter documentos; validar pendente/resultado sem aprovar automaticamente. | Cria ONG/vínculo/documentos; pode consultar CNPJá, geocoder e gravar Storage. | P1; remover somente ONG e objetos novos por IDs/prefixo autorizados. |
| NGO-02 | `PA-NGO-CREATOR`, `PA-NGO-ADMIN`, `PA-NGO-EDITOR`, `PA-NGO-MEMBER` | NGO-A fixture e quatro vínculos distintos. | Exercitar edição de perfil/roles/ownership; editor publica conteúdo, membro tenta gestão; resultados devem respeitar cada papel e escopo NGO. | Pode alterar vínculos/ONG e emitir auditoria. | P1; fixture descartável; não transferir/remover proprietário fora da massa autorizada. |
| PUB-01 | `PA-NGO-EDITOR`, `PA-NGO-ADMIN`, `PA-NGO-MEMBER`, anônimo | ONG ativa fixture; conteúdo de teste. | Criar/editar/publicar/excluir post como papel autorizado; verificar página pública e tentativas equivalentes do membro/anônimo negadas. | Cria/edita/desativa post; imagem pode gravar Storage. | P1; apagar/desativar só post próprio da execução e limpar objeto prefixado. |
| VOL-01 | `PA-USER`, anônimo | Vaga fixture aberta, futura e com capacidade. | Consultar, candidatar, repetir candidatura, cancelar e tentar vaga cheia/encerrada; uma candidatura por usuário e estados coerentes. | Grava/cancela candidatura; pode gerar notificações. | P1; usar vaga/candidato descartáveis e caixa de notificação sink. |
| VOL-02 | `PA-NGO-ADMIN`/`PA-NGO-CREATOR` e candidaturas fixture | Vaga com candidaturas pendente/aprovada/recusada e duração válida. | Aprovar/recusar, finalizar aprovados com 1/5/60 minutos e decimais, conferir total individual/agregado e leitura do dashboard. | Muda status e grava horas/certificados; notificações podem ser enviadas. | P1; fixture transacional/descartável; não corrigir totais históricos. |
| DON-01 | `PA-NGO-ADMIN`, anônimo | Campanhas próprias ativa/inativa e metas sintéticas. | Criar/editar campanha; conferir visibilidade, limite positivo/centavos, meta e estado público. | Cria/edita campanha/imagem e gera auditoria. | P1; campanhas e imagens exclusivas do teste; sem divulgar campanha em site público. |
| DON-02 | `PA-USER`, plataforma Stripe sandbox | Conta conectada test mode; campanha própria; cartão/token de teste documentado. | Gerar cotação/checkout sandbox, simular sucesso/falha/webhook de teste e verificar status idempotente/valor sem execução live. | Persiste cotação/doação e cria objeto Stripe de teste/webhook. | P1; cancelar/expirar somente recursos sandbox criados pelo teste; nunca usar cartão real. |
| SOPH-01 | Anônimo | Backend/IA sandbox ou resposta determinística habilitada. | Abrir/fechar, navegar com ajuda pública, validar erro de API e que não há conversa persistente/mensagem sem login. | Apenas GET; não enviar prompt nem pedir ação. | P2; sem limpeza se nenhuma conversa for criada. |
| SOPH-02 | `PA-USER` | Conversa/fixture sintética e provedor de IA de teste. | Verificar contexto, navegação e prévia de candidatura; ação sensível só após confirmação explícita; testar cancelamento/falha sem submeter candidatura. | Mensagens e conversa são gravadas; possível chamada/custo de IA. | P1; usar prompt sem dados pessoais, fixture descartável e limite de custo; sem confirmar candidatura real. |
| MOD-01 | `PA-USER`, `PA-ADMIN-MODERATOR`, `PA-ADMIN-PLATFORM` | Post próprio fixture e fila de moderação vazia da fixture. | Criar relato, atribuir/revisar/resolver; conferir permissões por perfil, histórico e resposta pública do conteúdo. | Grava relato, atribuição, estado/auditoria e pode desativar post fixture. | P1; limpar só relato/conteúdo fixture conforme política de trilha. |
| MOD-02 | `PA-ADMIN-MODERATOR` ou `PA-ADMIN-PLATFORM`; `PA-USER-SUSPENDED` | Usuário teste sem conteúdo real; política/fixture de penalidade e apelação. | Aplicar restrição temporária fixture, tentar login/ação proibida, protocolar apelação, revisar/decidir e validar histórico/expiração. | Grava pontos, restrição, apelação e auditoria; pode enviar aviso. | P1; restrição temporária apenas no usuário teste; reverter por fluxo auditado e sink de notificação. |
| RBAC-01 | Os quatro perfis `PA-ADMIN-*` | Enforcement ativado só no ambiente autorizado; atribuições e contatos verificados; um superadmin reserva se testar ciclo de superadmin. | Login com fatores separados; conferir capabilities do auditor, moderador, plataforma e superadmin; verificar leitura/escrita permitida e 403 nos limites. | Cria desafios/sessão privilegiada/auditoria; envia e-mail+SMS se não houver sink. | P1; limpar sessões/desafios próprios, manter ao menos um `SUPER_ADMIN` elegível. |
| RBAC-02 | `PA-ADMIN-SUPER` e conta alvo fixture | RBAC ligado, justificativa e target ativo com e-mail/telefone verificados. | Conceder/alterar/revogar assignment em target descartável; confirmar auto-revogação de sessão e invariantes. | Grava atribuições, `ROLE_ADMIN`, sessões e trilha imutável. | P1; target descartável; nunca alterar a única atribuição superadministrativa. |
| SESSION-01 | `PA-USER`; perfis de admin | Sessões novas próprias em fixture; tempos de expiração conhecidos. | Login/refresh, reutilizar refresh anterior, expirar por inatividade/limite absoluto e logout; credenciais antigas devem falhar. | Grava/rotaciona/revoga sessões; MFA administrativo pode enviar códigos. | P1; revogar só sessões desta execução. |
| AUTHZ-01 | Anônimo, `PA-USER`, quatro papéis ONG, `PA-USER-SUSPENDED` | Recursos-alvo exclusivamente fixture; matriz de endpoints e permissões pré-aprovada. | Tentar GET e operações mutáveis de perfil/ONG/post/vaga/campanha/admin como cada sujeito; esperar 401/403 e estado da fixture intacto. | Requisições negativas podem gravar audit/rate-limit; chamadas mutáveis só contra alvos descartáveis. | P1; verificar snapshots antes/depois; remover apenas quaisquer criações próprias inesperadas. |

## 16. Ações manuais antes de executar a matriz

1. Identificar o proprietário/artefato da JVM 33156 e confirmar quais workers e integrações estão ativos. Atualizar a instância 8080 **em lugar**, sem iniciar uma segunda, somente quando o desenvolvedor confirmar a janela e o uso do Supabase compartilhado.
2. Confirmar hash/versão do backend em execução e do bundle de preview. O deploy público ainda está no código anterior; não usar a produção para validar o lote.
3. Informar, por mecanismo seguro fora deste chat, se já existem os 10 aliases de teste e seus meios de acesso; não enviar senhas, tokens, CPFs/CNPJs ou PII na conversa.
4. Confirmar mailbox sink, SMS sandbox com número controlado, CNPJá/geocoding/IA de teste, Storage isolado e Stripe test mode antes de qualquer fluxo que os invoque.
5. Disponibilizar CNPJ/CPF exclusivamente de fixture autorizada, sem gerar identificador de terceiro; aprovar os IDs da massa e o plano de limpeza restrito a esses IDs.
6. Confirmar a política do RBAC de teste e manter um `SUPER_ADMIN` elegível durante todo o ciclo; a configuração de produção permanece não verificada.
7. Para validar o acordeão de organizações visualmente, fornecer sessão da conta `PA-NGO-MEMBER` (com vínculo fixture ativo) e testar o perfil em largura desktop e móvel; sem essa sessão, o conteúdo do acordeão não é renderizado para inspeção visual confiável.

**Até essas ações:** não criar contas/fixtures, não submeter formulários autenticados, não testar recuperação, não iniciar fluxos de verificação de ONG, não provocar moderação/penalidade e não testar checkout. Nenhuma conta, NGO ou dado de teste foi criado neste adendo.


## 17. Curadoria automatizada de notícias sociais — implementação e validação — 28/11/2026

### Resultado e causa identificada

A seção Campanhas Sociais apresentava conteúdo estático antigo e não tinha fluxo integrado de coleta, validação, persistência e atualização. A implementação social acrescenta RSS/Atom, API pública e RSS 2.0, validação determinística e controles administrativos no painel existente, preservando o estilo atual.

A configuração inicial da implementação selecionava `grounding` sem provedor compatível; corrigi o modo padrão para `rss` em `application.properties` e `.env.example`. O modo RSS consulta somente feeds configurados; o backend não segue links de artigos. Não utilizei Search Grounding. Os termos adicionais oficiais do Gemini API vigentes desde 23/03/2026 vedam seu uso em aplicativos destinados ou provavelmente acessados por menores de 18 anos, e vedam coleta automatizada de links de Grounded Results para indexação/crawling. O Porto Ajuda aceita usuários a partir de 16 anos. Portanto, a classe de classificação Gemini foi deixada fora do registro de beans Spring; a variável de aprovação não a ativa. É necessário escolher um provedor/classificador com termos adequados antes de habilitar a curadoria. [Termos oficiais do Gemini API](https://ai.google.dev/gemini-api/terms)

O nome `gemini-3.5-flash-lite` está configurado no código, mas nenhuma chamada foi feita. Compatibilidade técnica do modelo ou plano não supera as restrições de uso. A tabela oficial atual informa custos de Search Grounding por consulta; nenhum custo de Gemini foi incorrido nesta validação. [Documentação oficial de modelos e preços](https://ai.google.dev/gemini-api/docs/pricing)

### Arquitetura implementada

- Descoberta RSS/Atom por endpoints configurados; timeout, limite de bytes, allowlist HTTPS, DNS público fixado, sem redirects ou retries. Links de notícia não são baixados.
- Validação de fonte, protocolo, data original (máximo sete dias), nove municípios da Baixada Santista, taxonomia social, trecho literal de evidência geográfica, sinais de iniciativa/benefício, score mínimo 75 e resumo de 150–300 caracteres.
- Persistência nova e aditiva, índices/constraints de URL e hash, deduplicação, histórico de execuções e lease PostgreSQL entre instâncias. `ON CONFLICT DO NOTHING` e estados oculto/bloqueado impedem republicação automática; sem deleção histórica.
- Worker configurável a cada 12 horas no fuso `America/Sao_Paulo`, sem coleta no startup; flags desligadas por padrão.
- Endpoints públicos `GET /noticias-sociais` e `GET /noticias-sociais/rss.xml`, com RSS escapado, GUID estável, origem, data e categorias.
- Painel administrativo com permissões dedicadas: leitura para auditor, moderador e administradores; moderação para moderador e administradores; refresh apenas para administrador de plataforma/superadministrador. Rotas têm autorização server-side, justificativa e auditoria.
- Frontend usa estados de carregamento/vazio/erro, `textContent`, links HTTPS e placeholder local; exibe disclosure de curadoria automática.

### Arquivos e migração

Implementação Java em [socialnews/](./backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/), controladores [SocialNewsController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/SocialNewsController.java) e [AdminSocialNewsController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AdminSocialNewsController.java), executor [SocialNewsRefreshExecutorConfiguration.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/config/SocialNewsRefreshExecutorConfiguration.java), configurações [application.properties](./backend/src/main/resources/application.properties) e [.env.example](./.env.example), SQL manual [20261128_noticias_sociais.sql](./backend/src/main/resources/db/manual/20261128_noticias_sociais.sql), UI pública [iniciativas.html](./public/pages/iniciativas.html), [iniciativas.css](./public/styles/iniciativas.css), [noticias-sociais.js](./public/components/noticias-sociais.js), [noticias-sociais-logic.js](./public/components/noticias-sociais-logic.js), painel [admin-social-news.js](./public/components/admin-social-news.js), [admin.js](./public/components/admin.js), [admin-rbac.js](./public/components/admin-rbac.js) e [index.html](./public/admin/index.html); permissões em [AdminPermission.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/admin/AdminPermission.java) e [AdminPermissionCatalog.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/admin/AdminPermissionCatalog.java).

A migração cria somente as três tabelas `noticias_sociais`, `noticias_sociais_refresh_state` e `noticias_sociais_refresh_runs`. Continua manual, não foi executada, e não altera dados/tabelas existentes. Ajustei seus limites de telemetria para uma requisição de classificador e até oito feeds por execução. Nenhuma consulta ou gravação no Supabase foi realizada.

### Configuração, uso de API e custo

Variáveis principais: `SOCIAL_NEWS_ENABLED=false`, `SOCIAL_NEWS_WORKER_ENABLED=false`, `SOCIAL_NEWS_DISCOVERY_MODE=rss`, `SOCIAL_NEWS_GEMINI_TERMS_APPROVED=false`, `SOCIAL_NEWS_GEMINI_MODEL`, `SOCIAL_NEWS_FEED_URLS`, `SOCIAL_NEWS_REFRESH_CRON`, `SOCIAL_NEWS_ADDITIONAL_SOURCE_HOSTS` e limites de itens/idade/relevância. Não ligar agora. Como não há classificador elegível registrado, runtime atual executa zero GET RSS, zero solicitações Gemini e zero writes; não houve custo externo. Após aprovação de provedor compatível, desenho limita coleta a no máximo oito GETs RSS e uma solicitação de classificação em lote por execução; sem uso real/tokens não há estimativa monetária confiável.

Não baixamos artigos nem imagens. A disponibilidade de RSS não constitui por si só licença para reutilização: confirmar com responsáveis termos de republicação, atribuição, trechos, resumos, imagens e frequência antes de ativar.

### Testes executados e limites

- `node --test tests/frontend/social-news.test.cjs`: **4 aprovados, 0 falhas** (URLs HTTPS, datas, corte de sete dias, limite de dez, segurança do DOM, estados/disclosure e bloqueio de ativação Gemini).
- Maven: classes `SocialNewsArticleValidatorTest`, `SocialNewsRssParserTest`, `SocialNewsSourcePolicyTest`, `SocialNewsRssWriterTest`, `SocialNewsRefreshServiceTest`, `AdminPermissionCatalogTest`: **26 aprovados, 0 falhas**. Compilou 326 classes principais e 136 classes de teste; somente as seis classes indicadas foram executadas. Cobertura inclui nove municípios, corte/data futura/ausente, XML RSS/Atom/XXE, política de URL/DNS, geração RSS, RBAC, flags desligadas, classificador ausente sem lease e concorrência do lease.
- Total: **30 testes automatizados aprovados, 0 falhas**.

Não iniciei backend/navegador, não consultei feeds pelo worker, Gemini, Stripe ou Supabase, não apliquei SQL e não criei fixtures. Persistência real, rotas em runtime, RBAC via sessão, acessibilidade visual, e termos/estabilidade efetivos dos feeds permanecem não testados.

### Próximas ações e decisão

1. Não habilitar Gemini/Search Grounding enquanto o produto puder ser acessado por menores e os termos atuais se aplicarem; aprovar outro classificador/provedor compatível ou decidir por curadoria sem IA.
2. Revisar direitos/termos e estabilidade das fontes RSS e as regras de resumo, atribuição e conteúdo editorial.
3. Revisar e aplicar manualmente o SQL apenas em ambiente isolado aprovado após backup; esta etapa não executou a migração.
4. Validar rotas, PostgreSQL, permissões, worker e layout num preview controlado antes da produção.
5. Só então avaliar as flags, observar métricas e conteúdo publicado.

**NO-GO para ativar/publicar a curadoria automática nesta fase.** O sistema está implementado e os testes automatizados passam, mas o classificador necessário está intencionalmente inativo por incompatibilidade de termos. As flags permanecem desligadas. Para rollback futuro, desabilitar flags e reverter somente os arquivos deste recurso; não remover tabelas/dados por `DROP`.

**Probes limitados de disponibilidade dos feeds (fora do worker):** foram feitas requisições GET públicas pontuais durante a revisão das fontes, sem baixar páginas de notícia. O RSS do G1 Santos e Região respondeu como XML e listou até 100 itens com datas entre 23 e 28/11/2026; o RSS da Prefeitura de Santos respondeu como XML com 10 itens entre 27 e 28/11/2026. O RSS antigo de Praia Grande tinha datas até 06/03/2024 e não foi incluído no padrão; Diário do Litoral redirecionou e foi omitido por política de redirects. Esses probes não são validação end-to-end do fetcher nem geraram persistência.


## 18. Auditoria final do módulo de usuário — 29/11/2026

### Escopo e método

Revisão somente de leitura, exceto por esta atualização do relatório. Não alterei código, Sophie, socialnews/RSS ou o patch de cadastro de ONG; não criei contas, não enviei e-mails/SMS, não usei credenciais, não alterei registros e não executei migrações. As alterações locais existentes foram preservadas. Os testes Spring selecionados usam mocks/MockMvc; não iniciei outro backend.

Inspecionei controllers, DTOs, serviços, filtros JWT/CSRF, páginas e testes; executei a suíte Node completa e testes Maven unitários/MockMvc. No site publicado, abri /login, o modal de recuperação, o primeiro passo do cadastro e /perfil sem autenticação. Não preenchi credenciais nem enviei formulários. A tela pública não apresentou overflow horizontal em 390 px e 1024 px. Não havia conta de teste autorizada, então operações autenticadas não foram executadas.

PARTIAL significa implementação presente, mas fluxo autenticado/integrado não demonstrado; NOT TESTED indica falta de evidência de execução, não ausência de código.

### Inventário funcional

| Funcionalidade | Status | Evidência e limite |
|---|---|---|
| Nome e CPF | PARTIAL | DTO valida nome obrigatório/tamanho e CPF; testes cobrem nome em branco e CPF inválido/pontuado/canônico. Sem cadastro HTTP. |
| E-mail e duplicidade | PARTIAL | Há validação/normalização e conflito genérico; testes mockados cobrem duplicidade e concorrência, sem banco compartilhado. |
| Nascimento e idade 16–120 | PARTIAL | Frontend testa idade 16, 120, data futura e inválida; backend também calcula esses limites, mas não há teste unitário do signup para as fronteiras. |
| Requisitos de senha | FAIL — P2 | Frontend exige 8 caracteres, maiúscula, minúscula, número e símbolo. DTO do cadastro exige apenas mínimo 8 e não define máximo; troca/redefinição aplicam regra mais forte. |
| Aceite de Termos/Privacidade | FAIL — P1 | A interface exige checkbox, mas DTO/backend não recebem nem persistem o aceite. Uma chamada direta à API contorna a checagem. |
| Verificação, expiração e reenvio de e-mail | PARTIAL | Token separado, validade 15 min, reenvio genérico e limites por IP/conta estão no código; sem inbox/envio real ou teste ponta a ponta. |
| Login válido/inválido e conta não verificada/inativa | PARTIAL | Testes unitários cobrem caminhos de sucesso/rejeição e conta inativa; nenhum login real foi feito. |
| Rate limiting | PASS (mock) | Testes exercitam limites por IP/conta; sem ensaio de carga. |
| Esqueci/redefinição de senha | PASS (mock) | Testes cobrem mensagem genérica, token hash de uso único/expirado, limite, revogação de sessões e pepper inválido. E-mail real não enviado. |
| Alteração de senha | PASS (mock) | Exige senha atual, confirmação e diferença da senha anterior; revoga sessões conforme opção. Sem conta real. |
| JWT/expiração/conta suspensa | PARTIAL | TTL do access token é 15 min; filtro verifica JWT, sessão e usuário ativo. Testes unitários cobrem tokens inválidos e sessão desativada; sem expiração cronometrada runtime. |
| Rotação e reuso de refresh token | PARTIAL | Hash armazenado é substituído e token anterior é rejeitado. Não encontrei detecção de replay que revogue a sessão/família; falta teste dedicado de concorrência/reuso. |
| Remember me e inatividade | PARTIAL | Sessão temporária: 12 h; persistente: até 180 dias e inatividade de 30 dias. Inspeção estática, sem teste temporal runtime. |
| Logout/revogação/cookies | PARTIAL | Logout valida propriedade da sessão e limpa cookies; cookies são HttpOnly, Secure configurável e SameSite=Lax. Testes cobrem CSRF/filtros, não ciclo real em HTTPS. |
| Dados pessoais/edição | PARTIAL | Perfil usa identidade autenticada. CPF/e-mail são imutáveis; nome social, telefone e CEP podem ser editados. Testes cobrem tentativas de CPF/e-mail. |
| Foto de perfil | PASS (MockMvc) | Testes cobrem CSRF, autenticação, remoção e referência do usuário; serviço limita tamanho/MIME. Storage remoto não foi acessado. |
| Causas sociais e acessibilidade | PARTIAL | Endpoints e UI existem; causas dependem do repositório/tabela estar disponível. Sem persistência autenticada no Supabase. |
| Associação com ONG | PARTIAL | Guards e interface existem; sem usuário membro real. |
| Candidaturas e histórico de voluntariado | PASS (unit/mock) | 31 testes do serviço e frontend cobrem candidatura, cancelamento, paginação e estados; sem writes de runtime. |
| Histórico de doações | PARTIAL | UI consulta endpoint autenticado com principal doador; testes são mockados, sem histórico persistido real ou Stripe. |
| Penalidades/recursos | PARTIAL | UI, serviços e guards têm testes frontend/backend de segurança; sem caso real. |
| Exclusão/cancelamento | PASS (unit/mock) | Testes cobrem agendamento de seis meses, revogação e reativação. Endpoint usa sessão existente sem pedir senha novamente. |
| Loading, mensagens e validação visual | PARTIAL | Suíte frontend passou; no site público, recuperação e cadastro abriram e passo vazio não avançou. Sem submissão válida. |
| Mobile/desktop | PARTIAL | Login/cadastro sem overflow em 390/1024 px; perfil autenticado não foi visualizado. |
| Teclado, tema escuro, alto contraste e escala | PARTIAL | Há componentes/testes de preferências e escala; sem validação autenticada de todos os estados no browser. |

### Achados e severidade

1. **P1 — aceite de termos somente no frontend.** [RequestUsuarioDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestUsuarioDTO.java#L7) não tem campo de consentimento; [AuthController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AuthController.java#L66) encaminha esse DTO; [UsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/UsuarioService.java#L74) não valida nem persiste aceite. A checkbox/validação estão em [login.html](./public/pages/login.html#L291) e [cadastro.js](./public/components/cadastro.js#L545), mas podem ser ignoradas por chamada direta à API.
2. **P2 — política de senha de cadastro é mais fraca que a exibida.** [RequestUsuarioDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestUsuarioDTO.java#L37) aceita senha de 8+ caracteres sem máximo; [cadastro-logic.js](./public/components/cadastro-logic.js#L1) exige quatro classes. A regra forte só se aplica em troca/redefinição.
3. **P2 — replay do refresh não revoga a sessão/família.** [SessaoUsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/SessaoUsuarioService.java#L78) rejeita o hash antigo após rotação, mas não conserva estado para detectar reuso e revogar a sessão nova.
4. **P2 — exclusão sem reautenticação recente.** [AuthController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AuthController.java#L187) agenda desativação usando a sessão existente, sem pedir senha atual. A espera de seis meses e o cancelamento reduzem o impacto, mas uma sessão roubada pode interromper acesso.
5. **P3 — cookie refresh duplicado no login por código.** [UsuarioController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/UsuarioController.java#L245) adiciona o mesmo cabeçalho Set-Cookie de refresh duas vezes.
6. **P3 — recurso quebrado no shell público.** Navegação de login/perfil registrou 404 em /assets/voz-icon.png; a página continuou operável. O recurso parece pertencer ao shell global de voz/ajuda e não foi alterado.

Não confirmei IDOR na inspeção estática: perfil, preferências, foto e históricos derivam identidade do principal; candidatura/doação usam o usuário autenticado. Testes mockados cobrem guards/escopo em rotas selecionadas, mas não substituem ataque dinâmico com duas contas descartáveis. Não confirmei falha P0.

### Testes automatizados

- Compilação completa do backend: `mvn -DskipTests compile` — **BUILD SUCCESS** (Maven reportou classes atualizadas; compilação terminou sem iniciar a aplicação).
- Frontend completo: node --test tests/frontend/*.test.cjs — **241 aprovados, 0 falhas**.
- Backend direcionado — **227 aprovados, 0 falhas**, incluindo login, DTO/CPF, abuso/rate limit, recuperação, sessões, exclusão/reativação, CSRF/foto, guards de página/admin, perfil ONG, candidaturas, doações mockadas, pontos/recursos e regressão do cadastro de ONG.
- Testes PostgreSQL/Supabase, incluindo UsuarioCpfPostgresIntegrationTest, PasswordRecoverySupabaseIntegrationTest e CandidaturaCapacidadePostgresIntegrationTest, foram excluídos.
- Cobertura ausente: serviço de cadastro com idade 16/120 e termo; replay/concorrência do refresh; confirmação/reenvio de e-mail ponta a ponta; fluxo autenticado de login/perfil/consentimento. RequestUsuarioDTOTest valida CPF/nome/data futura, não o limite de idade dentro do serviço.

### Browser/runtime

Somente GET público: /login abriu; modal de recuperação apareceu; primeiro passo do cadastro abriu e permaneceu vazio; /perfil redirecionou para /login. Leituras anônimas de preferências, perfil, candidaturas e histórico retornaram 401 e não renderizaram dados privados. Viewports públicos de 390 e 1024 px não tiveram overflow horizontal.

Login válido, cadastro, confirmação/reenvio de e-mail, recuperação, sessão, logout, preferências e dados de perfil **não foram testados em runtime**: exigem fixtures descartáveis, mailbox/SMS sink e podem gravar no Supabase. Nenhuma conta foi criada; nenhum e-mail/SMS/Stripe foi chamado.

### Arquivos examinados e alterações

Principais pontos: [AuthController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AuthController.java), [UsuarioController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/UsuarioController.java), [UsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/UsuarioService.java), [UsuarioLoginService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/UsuarioLoginService.java), [SessaoUsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/SessaoUsuarioService.java), [RecuperacaoSenhaService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/RecuperacaoSenhaService.java), [AutenticacaoAbusoUsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/AutenticacaoAbusoUsuarioService.java), [SecurityConfiguration.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/segurity/SecurityConfiguration.java), [JwtAuthFilter.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/segurity/JwtAuthFilter.java), [cadastro.js](./public/components/cadastro.js), [cadastro-logic.js](./public/components/cadastro-logic.js), [login.js](./public/components/login.js), [perfil.js](./public/components/perfil.js) e [perfil-historico.js](./public/components/perfil-historico.js).

Atualizei apenas este relatório. Nenhum arquivo de código foi modificado nesta auditoria.

### Ordem recomendada e fixtures

1. **P1:** levar aceite/versionamento de termos ao contrato e à validação/persistência backend.
2. **P2:** alinhar senha de cadastro/troca/redefinição, definir máximo comum e adicionar teste de signup com idade/termos/senha.
3. **P2:** definir resposta a replay de refresh e cobrir rotação concorrente.
4. **P2:** avaliar reautenticação para agendar exclusão.
5. Com autorização explícita, criar fixtures descartáveis PA-USER-VERIFIED, PA-USER-PENDING, PA-USER-SUSPENDED, PA-USER-SECOND, PA-NGO-MEMBER e papéis admin de teste; usar mailbox/SMS sink, Storage prefixado e Stripe mock/sandbox. Não usar contas reais nem alterar registros existentes.
6. Depois da aprovação, executar smoke tests autenticados no ambiente de desenvolvimento Supabase e remover somente artefatos identificados da fixture.

**Readiness: PARTIAL / NO-GO para declarar o módulo pronto para a exposição autenticada.** A suíte automatizada está verde, mas há P1 de consentimento apenas frontend, divergência P2 de senha e ausência de runtime autenticado. Corrigir P1/P2 e concluir smoke tests com fixtures autorizadas antes de considerar pronto. Nenhuma correção foi implementada.

## 19. Lote 01 — correções do módulo de usuário — 29/11/2026

Esta seção supersede, para os seis itens deste lote, as classificações e limitações registradas na seção 18.

### Resultado e causa raiz

| Item | Resultado | Causa raiz / decisão |
|---|---|---|
| 1. Aceite dos termos e política | Corrigido | O contrato público de cadastro não recebia consentimento e não havia trilha persistida. O cadastro agora requer flags separadas para aceite dos Termos e ciência da Política; versões são escolhidas no servidor e dois eventos recebem timestamp do servidor na mesma transação da conta. |
| 2. Política de senha | Corrigido | Cadastro só verificava tamanho mínimo, enquanto alteração e recuperação tinham checagens próprias. A validação agora é central, igual à interface, e limita a 128 pontos de código Unicode. O encoder é Argon2id, portanto não há limite de 72 bytes de BCrypt. Nenhuma senha existente foi regravada; o login normal não aplica a nova complexidade. |
| 3. Replay do refresh | Corrigido | A rotação substituía o único hash conhecido e descartava o vínculo com tokens já consumidos. Agora cada hash SHA-256 consumido fica ligado à sessão, com lock pessimista e atualização na mesma transação. Reuso nos primeiros 30 segundos é rejeitado como possível refresh concorrente e responde 409 sem limpar cookies; depois da janela, o replay confirmado revoga somente aquela sessão. O filtro JWT já consulta a sessão revogada para bloquear access tokens. |
| 4. Exclusão da conta | Corrigido | O endpoint aceitava qualquer sessão válida sem confirmar a senha recente. Agora exige a senha atual, limita falhas a cinco por conta em 15 minutos, não registra nem devolve a senha e conserva o prazo de seis meses, a reativação e a revogação das sessões existentes. |
| 5. Cookie duplicado | Sem correção de produção necessária | Reinspeção mostrou que o fluxo local já emitia exatamente um `PA_ACCESS` e um `PA_REFRESH`; eram dois cookies intencionais, não duas cópias de refresh. A conclusão anterior de duplicidade foi incorreta. Foi adicionado teste de regressão para contagem e atributos `HttpOnly`, `Secure` e `SameSite=Lax`. |
| 6. `voz-icon.png` | Correção local preservada; publicação pendente | O código local continua sem referência ao PNG e mantém o SVG/controle local de voz em [support-voice.js](./public/components/support-voice.js). O site publicado ainda carrega `support-voice.js` que solicita `/assets/voz-icon.png`, e o navegador registrou 404. A divergência entre bundle local e publicado indica versão publicada desatualizada; não alterei Sophie nem recriei a correção. |

### Persistência, compatibilidade e implantação

A migração aditiva é [20261129_user_module_batch_01.sql](./backend/src/main/resources/db/manual/20261129_user_module_batch_01.sql). Ela cria `usuario_aceites` e `sessoes_usuario_refresh_consumidos`, seus índices e restrições. Eventos de aceite não são retroativamente inventados. Se uma conta for eliminada definitivamente, o FK anonimiza o vínculo (`ON DELETE SET NULL`) e preserva o evento; hashes de refresh são removidos junto com a sessão (`ON DELETE CASCADE`).

**Ordem manual necessária:**

1. Fazer backup do Supabase de desenvolvimento e revisar a migração com o operador responsável.
2. Aplicar manualmente este único arquivo SQL no banco de desenvolvimento, sem executar scripts de produção nem criar backfill.
3. Confirmar tabelas, FKs, índices e permissões para o usuário JDBC da aplicação.
4. Só então subir a versão do backend/frontend em ambiente isolado e executar smoke tests autenticados; `ddl-auto=validate` exige que as novas tabelas existam antes da inicialização.

Não executei a migração nem alterei registros. Usuários atuais continuam podendo autenticar sem aceite histórico fabricado ou uma nova barreira de login. Novos cadastros exigem os dois acknowledgments e criam dois registros com as versões servidoras `2026-11-29`; qualquer atualização dos documentos deve avançar as constantes de versão no backend junto à versão publicada dos componentes. A preferência opcional de personalização continua fora dessa trilha. Senhas e hashes atuais permanecem intactos; sessões ativas não foram revogadas. Tokens consumidos antes da implantação não podem ser retrospectivamente identificados; replay é rastreável a partir da primeira rotação feita pela nova versão. Sessões administrativas não compartilham a tabela de refresh regular. Nenhuma variável de ambiente nova é necessária.

### Arquivos do lote

**Novos arquivos de produção e migração:** [RequestCadastroUsuarioDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestCadastroUsuarioDTO.java), [RequestConfirmarExclusaoDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestConfirmarExclusaoDTO.java), [UsuarioAceite.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/entity/UsuarioAceite.java), [RefreshTokenConsumido.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/entity/RefreshTokenConsumido.java), [UsuarioAceiteRepository.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/repository/UsuarioAceiteRepository.java), [RefreshTokenConsumidoRepository.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/repository/RefreshTokenConsumidoRepository.java), [PoliticaSenhaUsuario.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/PoliticaSenhaUsuario.java) e a migração acima.

**Produção modificada:** [AuthController.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AuthController.java), [UsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/UsuarioService.java), [SessaoUsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/SessaoUsuarioService.java), [AutenticacaoAbusoUsuarioService.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/service/AutenticacaoAbusoUsuarioService.java), [RequestAlterarSenhaDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestAlterarSenhaDTO.java), [RequestRedefinirSenhaDTO.java](./backend/src/main/java/com/portoajuda/aplicacao_osc/dto/request/RequestRedefinirSenhaDTO.java), [cadastro.js](./public/components/cadastro.js), [cadastro-logic.js](./public/components/cadastro-logic.js), [login.html](./public/pages/login.html), [perfil.html](./public/pages/perfil.html), [perfil.js](./public/components/perfil.js) e [perfil.css](./public/styles/perfil.css).

**Testes novos/modificados:** [RequestCadastroUsuarioDTOTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/dto/request/RequestCadastroUsuarioDTOTest.java), [PoliticaSenhaUsuarioTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/PoliticaSenhaUsuarioTest.java), [UsuarioAgeBoundaryTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/UsuarioAgeBoundaryTest.java), [SessaoUsuarioRefreshReplayTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/SessaoUsuarioRefreshReplayTest.java), [UsuarioControllerCookieTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/controller/UsuarioControllerCookieTest.java), [AuthControllerTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/controller/auth/AuthControllerTest.java), [PageAccessSecurityTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/segurity/PageAccessSecurityTest.java), [UsuarioServiceAccountDataTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/UsuarioServiceAccountDataTest.java), [UsuarioServiceExclusaoTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/UsuarioServiceExclusaoTest.java), [SessaoUsuarioDesativadoTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/SessaoUsuarioDesativadoTest.java), [AutenticacaoAbusoUsuarioServiceTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/AutenticacaoAbusoUsuarioServiceTest.java), [PasswordRecoverySupabaseIntegrationTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/PasswordRecoverySupabaseIntegrationTest.java) (payload futuro atualizado; **não executado**), e [cadastro-logic.test.cjs](./tests/frontend/cadastro-logic.test.cjs). A regressão de ONG [OscServiceCreateTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/OscServiceCreateTest.java) foi executada sem alteração do patch de produção.

Não houve remoção de arquivo. Os arquivos locais preexistentes e mudanças de terceiros permanecem no workspace; `main` continua 13 commits atrás e sem staging/commit. Nenhuma alteração foi feita em socialnews/RSS ou Sophie; a correção do cadastro de ONG foi preservada.

### Validação

- Backend, lote direcionado completo: **244 testes, 244 aprovados, 0 falhas, 0 ignorados; BUILD SUCCESS**. Incluiu os testes novos de aceites, política Unicode, idades 16/120, replay, exclusão e cookie, além de CPF, login, recuperação, administração e criação de ONG. Após a alteração final do FK de aceites para `ON DELETE SET NULL`, rodei novamente o recorte principal do módulo: **95 testes, 95 aprovados, 0 falhas; BUILD SUCCESS**.
- Frontend completo: `node --test tests/frontend/*.test.cjs` — **242 aprovados, 0 falhas**. Inclui cadastro, perfil, acessibilidade e regressão local do assistente de voz.
- Compilação backend após o ajuste final do mapeamento de histórico: `mvn -DskipTests compile` — **BUILD SUCCESS**, 336 fontes Java compiladas.
- Os testes PostgreSQL/Supabase, inclusive [PasswordRecoverySupabaseIntegrationTest.java](./backend/src/test/java/com/portoajuda/aplicacao_osc/service/PasswordRecoverySupabaseIntegrationTest.java), não foram executados. Não houve teste de concorrência real contra Postgres, nem runtime autenticado, e-mail/SMS, Storage ou pagamento. A concorrência foi exercitada por mocks e contrato de lock pessimista; o teste final com banco deve ocorrer apenas num fixture isolado após migração.
- Não houve login real, criação de conta, chamada Gemini, mutação Supabase, execução SQL, inicialização de servidor, commit, push ou deploy.

### Segurança, limitações, rollback e recomendação

Os refresh tokens continuam aleatórios de 256 bits; o banco armazena somente SHA-256, e os registros históricos são indexados/únicos por hash. Locks `PESSIMISTIC_WRITE` serializam refreshes em múltiplas instâncias; a janela de 30 segundos absorve a segunda aba concorrente sem revogar sessão nem limpar cookies. Um replay posterior revoga somente o `sessao_id` correspondente; o filtro JWT rejeita access tokens dessa sessão. O teste com mocks não substitui uma corrida real PostgreSQL, que permanece validação necessária.

**Rollback seguro:** reverter o código para o artefato anterior se necessário, manter ambas as tabelas e os dados (não executar `DROP`), e desabilitar novos cadastros até restaurar uma versão que imponha e persista os aceites. Sessões/hash de senha existentes não precisam ser invalidados. Se o problema surgir após aplicar a migração, não removê-la: `usuario_aceites` preserva eventos e a tabela de refresh pode ser ignorada pela versão anterior. Não há rollback SQL destrutivo preparado.

**Recomendação: NO-GO para publicar ou ativar este lote neste momento.** O código compila e as suítes mockadas estão verdes, mas a migração manual ainda não foi aplicada e não houve validação Postgres/runtime isolada. Próxima etapa autorizável: backup + aplicação manual no Supabase de desenvolvimento, smoke test com contas descartáveis/mailbox de captura, teste concorrente em Postgres isolado e publicação coordenada do bundle local corrigido de voz.
