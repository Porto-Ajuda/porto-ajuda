# Porto Ajuda — inventário prévio para limpeza de dados

**Data do inventário:** 25/11/2026  
**Escopo:** conexão Supabase PostgreSQL configurada no `.env`, consultas exclusivamente de leitura (`SET TRANSACTION READ ONLY`), encerradas com `ROLLBACK`. Nenhum `INSERT`, `UPDATE`, `DELETE`, migration, chamada Stripe ou operação de Storage foi realizada.

## Resultado e decisão

**A limpeza não está pronta para execução.** O escopo solicitado foi identificado sem ambiguidade, mas há quatro bloqueios que precisam ser revisados antes de qualquer exclusão:

1. **Backup criado, mas restaurabilidade completa não verificada.** O archive custom-format foi criado em `C:\Users\MarBrasil\AppData\Local\PortoAjuda\ProtectedBackups\portoajuda-postgres-full-20261125-114112.dump` (952.408 bytes; SHA-256 `EEF2E60FD975237DE03B3EB61C4155D103C4BEE62AC27D394F89530F0E31504E`). `pg_restore --list` terminou com código 0 e listou 1.278 entradas, incluindo tabelas/dados de `public`, `auth`, `storage`, `realtime` e `vault`. O restore estrutural isolado (com owners/ACLs omitidos) em PostgreSQL 18.6 falhou porque o ambiente local não tem a extensão Supabase `supabase_vault`; com transação única, confirmei rollback completo (0 schemas/objetos de usuário). Portanto, isso valida o archive, mas **não** comprova uma restauração completa compatível com Supabase nem a recuperação de roles/ACLs.
2. **Um evento Stripe não pode ser classificado pelo schema atual.** Há uma doação `PAGA` em `livemode=false`, com sessão Stripe e sem PaymentIntent (1 linha), e 1 evento `checkout.session.completed`; a tabela de eventos não grava `livemode` e não tem FK para a doação. A doação observada é de teste, mas não é possível provar apenas pelo banco que o evento é o mesmo evento de teste. Nenhum registro de doação com `livemode=true` foi encontrado. O evento e a doação ficam fora da limpeza até conferência manual do modo/evento.
3. **Históricos protegidos impedem a limpeza integral.** Triggers rejeitam alterações/remoções em histórico de decisões de denúncias, ledger de pontos, recursos, eventos de verificação e histórico de suporte. Não vou contornar esses triggers. Esses dados também sustentam FKs `RESTRICT` para ONGs e outros registros.
4. **Há dependências de ONGs fora da lista preservada.** 23 solicitações de verificação e 114 isenções legadas referenciam outras ONGs e usam FKs `RESTRICT`; 53 ONGs fora da lista têm histórico de revisão de denúncias. Excluir as 135 ONGs pretendidas falharia pelas FKs e pela proteção de conteúdo.

O SQL destrutivo anterior foi substituído: além dos bloqueios, ele removia desafios de autenticação e registros Stripe, contrariando o requisito atual de preservar toda a autenticação e não alterar registros financeiros. O arquivo no mesmo caminho agora é um inventário somente leitura; não contém `DELETE`, `TRUNCATE`, `DROP` nem migration.

## ONGs protegidas — correspondência única

| Nome cadastrado | ID | CNPJ | Correspondências exatas |
|---|---:|---:|---:|
| Casa da Esperança | 10 | 58218207000117 | 1 |
| Casa da Vó Benedita | 11 | 55674980000108 | 1 |

As duas linhas têm conta de criador existente. Há 3 associações atuais: 2 cargos CRIADOR e 1 ADMINISTRADOR. Há 6 relações de causas para essas ONGs e 0 relações ODS. Devem ser preservadas as duas linhas de `oscs`, suas três associações de membro, as seis relações de causa e as relações de propriedade/conta correspondentes.

**Escopo corrigido em 25/11/2026:** preservar somente usuários de `public.usuarios` com `id <= 60`. A consulta somente leitura encontrou **6 usuários retidos** (`47, 48, 50, 51, 52, 53`) e **324 usuários excluídos** (`id > 60`); há **54 IDs ausentes** no intervalo 1–60 (`1–46`, `49`, `54–60`). Esses números são uma fotografia da origem e o export exige nova conferência antes de ser executado. Nenhuma conta com ID acima de 60 será adicionada para satisfazer referências de terceiros. `auth.users` contém 0 linhas nesta conexão. Manter as 3 linhas de `roles`, somente 13 relações `usuario_roles` dos usuários retidos e 3 preferências; as 80 sessões continuam excluídas para exigir novo login.

Os criadores das duas ONGs são o usuário 47; o usuário 51 é ADMINISTRADOR da ONG 11. Os três são retidos. Os dois administradores de plataforma com atribuição `ACTIVE` são os usuários 47 e 48; ambos são retidos. Nenhum criador, vínculo CRIADOR/ADMINISTRADOR das ONGs protegidas ou administrador de plataforma ativo depende de usuário com ID acima de 60. Campos de auditoria das duas linhas de ONG também apontam apenas ao usuário 47.

### Dependências de usuários excluídos

A auditoria read-only de FKs encontrou referências a usuários `id > 60` em `admin_assignments.usuario_id` (16 revogadas), `admin_auth_challenges.usuario_id` (15), `admin_privileged_sessions.usuario_id` (14), `codigos_autenticacao.usuario_id` (1), `content_moderation_blocks.created_by_user_id` (2), `historico_status_osc.id_usuario` (2), `moderation_point_restrictions.subject_user_id` (43), tabelas de verificação de representantes (22 solicitações, 74 eventos, 50 evidências e 28 submissões), `osc_membros.id_usuario` (52), `oscs.id_usuario_arquivou` (2), `oscs.id_usuario_criador` (83), `post.id_usuario` (50), `sessoes_usuario.usuario_id` (34), tabelas de suporte (1 conversa, 3 mensagens e 1 evento), e `usuario_roles.id_usuario` (60). Esses registros são excluídos do novo ambiente; as duas ONGs preservadas e suas três associações de membros não têm referência a usuário acima do corte. Relações sem FK declarada e snapshots de auditoria devem permanecer sujeitas às verificações de destino; os scripts abortam se uma referência essencial das duas ONGs ou um administrador ativo sair do escopo.

## Inventário por tabela

“Candidatas a excluir” são contagens observadas, não contagens já aprovadas para remoção. Tabelas bloqueadas não devem ser apagadas sem um fluxo de retenção autorizado que mantenha as regras do banco.

| Tabela | Linhas atuais | Plano pretendido / preservação | Situação |
|---|---:|---|---|
| `admin_assignments` | 18 | Migrar somente 2 atribuições ACTIVE; 16 REVOKED ficam no arquivo antigo | Preservar RBAC ativo |
| `admin_auth_challenges` | 89 | Não migrar desafios temporários; reautenticação após a troca | Excluir do ambiente ativo |
| `admin_auth_controls` | 94 | Não migrar contadores/locks transitórios | Inicializar estado operacional limpo |
| `admin_auth_deliveries` | 137 | Não migrar entregas/desafios temporários | Excluir do ambiente ativo |
| `admin_operation_audit_events` | 56 | Auditoria administrativa append-only | Bloqueada por trigger; preservar |
| `admin_privileged_sessions` | 52 | Não migrar sessões administrativas; admins entram novamente | Excluir do ambiente ativo |
| `admin_security_audit_events` | 473 | Auditoria de segurança | Preservar |
| `candidaturas_voluntariado` | 9 | Excluir todas | Candidata; depende da exclusão das vagas |
| `codigos_autenticacao` | 6 | Não migrar códigos temporários; exigir novo login/verificação | Origem arquivada |
| `content_moderation_blocks` | 132 | Excluir bloqueios de conteúdo | Candidata; referências e alvos dependem das denúncias/históricos |
| `content_report_review_history` | 129 | Escopo pede exclusão | **Bloqueada:** trigger imutável; 72 revisões de OSC e 57 de publicação |
| `content_reports` | 59 | Excluir todas | Candidata; 4 denúncias de OSC e 55 de publicações |
| `doacao_stripe_events` | 1 | Não excluir até classificar o modo do evento | **Bloqueio financeiro** |
| `doacoes` | 1 | Uma linha `PAGA`, modo teste (`livemode=false`), sessão presente, sem PaymentIntent | **Bloqueio financeiro/manual** |
| `donation_campaign_contributions` | 0 | Excluir 0 | Sem linhas |
| `donation_campaign_ledger_entries` | 0 | Excluir 0 | Sem linhas |
| `donation_campaign_moderation_history` | 0 | Excluir 0 | Sem linhas |
| `donation_campaign_quotes` | 0 | Excluir 0 | Sem linhas |
| `donation_campaign_stripe_events` | 0 | Excluir 0 | Sem linhas |
| `donation_campaigns` | 1 | Excluir campanha; suas tabelas financeiras têm 0 linhas | Candidata; ONG proprietária está fora da lista protegida |
| `donation_fee_rules` | 1 | A única linha é enabled e test_only; não copiar como regra de produção | Bloqueio de configuração financeira |
| `historico_status_osc` | 59 | Excluir histórico, inclusive das ONGs protegidas, conforme escopo | Candidata; FK permite `SET NULL` ao excluir ONG |
| `moderation_appeals` | 57 | Escopo pede exclusão | **Bloqueada:** trigger imutável e FK `RESTRICT`; 1 associada a ONG protegida, 56 a outras |
| `moderation_point_ledger` | 181 | Escopo pede exclusão | **Bloqueada:** ledger append-only; 82 de usuários, 7 de ONGs protegidas, 92 de outras |
| `moderation_point_restrictions` | 95 | Excluir restrições derivadas | Candidata; 43 usuários, 1 ONG protegida, 51 outras ONGs |
| `ngo_representative_verification_ai_job_events` | 32 | Histórico de verificação | **Bloqueada:** trigger de imutabilidade/retenção |
| `ngo_representative_verification_ai_jobs` | 10 | Jobs de verificação | **Bloqueada:** triggers de proteção |
| `ngo_representative_verification_applications` | 23 | Todas referem ONGs fora da lista protegida | **Bloqueada:** trigger e FK `RESTRICT` |
| `ngo_representative_verification_audit_metadata_redactions` | 0 | Excluir 0 | Sem linhas |
| `ngo_representative_verification_config` | 1 | Preservar configuração do sistema | Preservar |
| `ngo_representative_verification_disposal_metadata_redactions` | 0 | Excluir 0 | Sem linhas |
| `ngo_representative_verification_evidence_disposal_events` | 0 | Excluir 0 | Sem linhas |
| `ngo_representative_verification_legacy_exemptions` | 116 | Preservar 2 das ONGs protegidas; 114 apontam para outras ONGs | **Bloqueada:** append-only e FK `RESTRICT`; bloqueia excluir outras ONGs |
| `ngo_representative_verification_retention_approval_events` | 0 | Excluir 0 | Sem linhas |
| `ngo_representative_verification_events` | 79 | Eventos de auditoria de verificação | **Bloqueada:** append-only/retenção |
| `ngo_representative_verification_evidence` | 51 | Evidências de verificação | **Bloqueada:** trigger; objetos de Storage associados não serão apagados |
| `ngo_representative_verification_submissions` | 29 | Envios de verificação | **Bloqueada:** trigger e FKs `RESTRICT` |
| `osc_causas` | 33 | Excluir 27; preservar 6 das duas ONGs | Candidata parcial |
| `osc_membros` | 59 | Excluir 56; preservar 3 associações das duas ONGs | Candidata parcial |
| `osc_ods` | 18 | Excluir 18; preservar 0 das duas ONGs | Candidata |
| `oscs` | 137 | Preservar IDs 10 e 11; excluir 135 | **Bloqueada:** denúncias/revisões, verificações, isenções, campanha, Stripe e outras FKs |
| `phone_verification_challenges` | 2 | Não migrar desafios temporários | Origem arquivada |
| `post` | 57 | Excluir todas, inclusive 5 associadas às ONGs protegidas | **Bloqueada parcialmente:** trigger impede excluir conteúdo com denúncia/revisão; 51 publicações têm histórico de revisão |
| `post_causas` | 0 | Excluir 0 | Sem linhas |
| `preferencias_acessibilidade` | 3 | Preservar preferências de usuários | Preservar |
| `recuperacoes_senha` | 2 | Não migrar tokens de recuperação | Origem arquivada |
| `roles` | 3 | Preservar referências de perfil | Preservar |
| `sessoes_usuario` | 80 | Não migrar sessões; todos os usuários fazem login novamente | Excluir do ambiente ativo |
| `stripe_accounts` | 3 | Uma associação às ONGs protegidas; duas a outras; todas `livemode=false` | Não alterar sem revisão Stripe separada |
| `support_conversation_events` | 51 | Histórico de suporte | **Bloqueada:** append-only/FK `RESTRICT` |
| `support_conversations` | 17 | Conversas de suporte | **Bloqueada:** trigger de identidade/imutabilidade |
| `support_messages` | 142 | Mensagens de suporte | **Bloqueada:** append-only/FK `RESTRICT` |
| `support_retention_authorizations` | 0 | Excluir 0 | Sem linhas |
| `support_volunteer_application_drafts` | 0 | Excluir 0 | Sem linhas |
| `support_volunteer_application_receipts` | 1 | Excluir recibo de aplicação de suporte | Candidata; requer revisar idempotência/retention |
| `usuario_roles` | 73 | Migrar 13 associações somente dos usuários `id <= 60`; 60 ficam na origem | Escopo seletivo |
| `usuarios` | 330 | Migrar 6 (`id <= 60`); excluir do destino 324 (`id > 60`) | Escopo seletivo |
| `vagas_voluntariado` | 8 | Excluir todas | **Bloqueada parcialmente:** trigger protege associação com denúncias; depende de candidaturas/posts |

O inventário também encontrou tabelas nos schemas `auth` (27), `realtime` (3), `storage` (10) e `vault` (1). O plano SQL não altera esses schemas. A tabela `storage.objects` contém **17 objetos no bucket `imagens-publicas` e 52 em `ngo-representative-evidence`**. Eles não serão removidos automaticamente; referências em `certificado_object_key`, imagens e evidências podem ficar órfãs após uma exclusão posterior.

## Comparação de estratégias

| Critério | A. Limpeza seletiva no banco atual | B. Banco/ambiente novo e migração seletiva |
|---|---|---|
| Integridade/FKs | Alto risco; há 129 revisões imutáveis, 181 lançamentos, 57 recursos, verificações e FKs `RESTRICT`. O fluxo atual não permite excluir esses registros sem uma política de retenção aprovada. | O banco de origem fica intacto. O novo ambiente recebe apenas schema/referências e o conjunto aprovado de usuários/ONGs; FKs são validadas antes do corte. |
| Auditoria imutável | Não pode ser removida diretamente. Desabilitar triggers é proibido e poderia quebrar a trilha de auditoria. | Mantida no banco antigo, isolado como arquivo de retenção. O banco ativo novo não recebe históricos que não fazem parte do escopo preservado. |
| Compatibilidade | Evita troca de conexão, mas exige um fluxo de retenção específico e várias exclusões coordenadas; os bloqueios atuais impedem concluir a limpeza integral. | Complexidade maior: bootstrap do schema Supabase compatível (incluindo `supabase_vault`), carga seletiva, atualização de sequências e validação de permissões/RLS. |
| Autenticação | Mais simples operacionalmente; porém a limpeza não pode tocar credenciais, papéis, sessões nem desafios enquanto o requisito for preservar as contas aprovadas. | Copiar apenas os 6 usuários com `id <= 60`, seus hashes, perfis e papéis válidos; manter `auth.users` vazio e não copiar sessões/tokens. Preservar IDs e testar login com reautenticação em staging. Contas com ID `>60` não podem ser adicionadas por causa de referências. |
| Storage | Nada muda no Storage, mas exclusões de linhas podem deixar arquivos órfãos. | Storage é por projeto e não vem no `pg_dump`; deve continuar intacto no projeto antigo até mapear quais imagens/evidências são necessárias. Não copiar nem excluir objetos nesta fase. |
| Stripe Connect | FKs de `stripe_accounts` impedem excluir duas ONGs; a limpeza direta não deve remover nem alterar mapeamentos. | Manter os registros financeiros/eventos no arquivo antigo. Para o novo ambiente, revisar se o mapeamento da ONG 10 é necessário e copiá-lo somente após decisão explícita; nenhuma chamada ou alteração Stripe é recomendada nesta fase. |
| Rollback | Requer snapshot restaurável confirmado; ele ainda não foi verificado. | Mais reversível se o banco antigo permanecer intocado e a troca só ocorrer após validação: a aplicação pode voltar à conexão antiga. Ainda é necessário um backup compatível e uma janela de cutover aprovada. |

**Recomendação: estratégia B**, condicionada a um backup cuja restauração completa seja testada em um projeto Supabase compatível. Ela evita contornar triggers e preserva o original como arquivo de recuperação/auditoria. O teste local PostgreSQL 18 não foi compatível: faltou `supabase_vault`. Isso não prova que o archive esteja corrompido, mas deixa a restauração incompleta e impede o corte.

### Dependências confirmadas para staging

- **Origem:** PostgreSQL 17.11. O utilitário disponível é `pg_dump/pg_restore` 18.6; a tentativa local falhou em `supabase_vault` 0.3.1. Um alvo deve ser Supabase gerenciado compatível, com essa extensão e as versões requeridas, não um PostgreSQL vanilla.
- **Staging disponível:** não há configuração/conexão de staging neste ambiente; Docker e Supabase CLI também não estão instalados. Nenhum projeto ou recurso pago foi criado.
- **Extensões observadas:** `pg_stat_statements 1.11`, `pgcrypto 1.3`, `plpgsql 1.0`, `supabase_vault 0.3.1` e `uuid-ossp 1.1`.
- **RLS e políticas:** em `public`, 46 de 58 tabelas têm RLS e há 8 policies; 0 tabelas usam FORCE RLS. Há também RLS nas tabelas Supabase de `auth`, `storage` e `realtime`; esses schemas devem vir do projeto gerenciado, não ser clonados como schemas de aplicação.
- **Funções/triggers:** 41 funções em `public`; 54 triggers públicos, incluindo imutabilidade de histórico, consistência de apelações, proteção contra apagar conteúdo reportado e auditorias de suporte/verificação. O schema-only de `public` precisa preservar funções, constraints, índices, triggers e policies.
- **Roles:** o projeto usa roles gerenciadas `anon`, `authenticated`, `authenticator`, `service_role`, `postgres`, `supabase_admin`, `supabase_auth_admin`, `supabase_storage_admin`, `supabase_realtime_admin`, `supabase_replication_admin`, `supabase_read_only_user` e `pgbouncer`. `pg_dump` de um banco não exporta definições globais/senhas dessas roles; o projeto Supabase de destino deve provisioná-las.
- **Roles da aplicação:** a aplicação inicializa `ADMIN`, `USUARIO` e `OSC`; no banco atual seus IDs são 1, 2 e 3. Importar os IDs preserva `usuario_roles`. `admin_assignments` tem 2 ACTIVE e 16 REVOKED; só as 2 ACTIVE são necessárias ao RBAC operacional do destino.
- **Taxas de campanha:** existe somente 1 regra `CARD`, enabled e `test_only=true`; não há regra de produção. O código mantém pagamentos de campanha desabilitados por padrão. Não copiar a regra de teste nem habilitar pagamentos; uma regra de produção requer decisão financeira separada.

### Dados para o novo ambiente

- **Preservar:** somente os 6 usuários `id <= 60` (IDs observados `47,48,50,51,52,53`), seus password hashes, perfis, flags e relações; 3 `roles`, 13 `usuario_roles`, 3 preferências e as 2 atribuições administrativas ACTIVE dos usuários 47 e 48. Excluir do destino os 324 usuários `id > 60`. `auth.users` permanece vazio. Não migrar os 80 tokens de sessão, 6 códigos, 2 recuperações, 2 desafios de telefone, desafios/entregas administrativas ou 52 sessões privilegiadas; exigir novo login, mantendo esses registros na origem arquivada.
- **Preservar:** OSC 10 e 11, seus usuários proprietários, os 3 vínculos (2 CRIADOR e 1 ADMINISTRADOR), 6 relações `osc_causas`, dados de perfil/configuração e as referências necessárias.
- **Preservar como configuração:** `ngo_representative_verification_config`, papéis, políticas e parâmetros necessários. Não importar a linha `donation_fee_rules` porque é enabled/test_only; a aplicação não tem regra de produção na origem, então pagamentos de campanha precisam de uma decisão/configuração aprovada separadamente.
- **Não alterar nem apagar:** o registro de doação de teste, o evento Stripe não classificado e os 3 mapeamentos `stripe_accounts`. Os dados financeiros permanecem no ambiente antigo arquivado. Há 0 doações live-mode observadas; a relação evento/doação ainda precisa ser confirmada em modo somente leitura. A única regra de taxa é `test_only=true`; nenhuma regra de produção foi encontrada, então pagamentos de campanha não podem ser declarados funcionais no destino até haver uma decisão separada.
- **Não carregar no banco ativo novo, após aprovação:** as 135 outras ONGs, os 57 posts, 8 vagas, 9 candidaturas, 59 denúncias, 132 bloqueios, 59 eventos de status, 95 restrições e campanha de teste. Históricos protegidos ficam no arquivo antigo até uma política de retenção autorizada; não são removidos nem têm triggers desabilitados.

Escopo CSV preparado: `usuarios` 6 (`id <= 60`); `roles` 3; `usuario_roles` 13; `preferencias_acessibilidade` 3; somente `admin_assignments` ACTIVE pertencentes a usuário retido (2); `oscs` 2; `osc_membros` somente quando ONG e usuário são preservados (3); `osc_causas` 6; `osc_ods` 0; `ngo_representative_verification_config` 1; e `ngo_representative_verification_legacy_exemptions` apenas para IDs 10 e 11 (2). Pré-condições confirmam o conjunto de IDs observado e abortam se algum criador/membro CRIADOR/ADMINISTRADOR das ONGs ou administrador ativo estiver acima do limite. As sequences existentes de `usuarios`, `roles` e `oscs` são reposicionadas após import. O pós-check exige 6 usuários, IDs importados somente do conjunto aprovado e zero `id > 60`. Nenhum CSV foi criado nesta etapa.

Para preservar a continuidade de autenticação, a migração precisa manter IDs e hashes dos 6 usuários aprovados, papéis e segredos de runtime necessários inalterados, sem carregar sessões ou tokens; os usuários farão login novamente. Testar o fluxo em staging antes de qualquer corte. Nenhuma exportação/importação ou troca de conexão foi feita.

### Dependências de Storage das contas preservadas

As duas logos das ONGs e quatro fotos de perfil dos usuários retidos usam URLs Supabase Storage, e os 6 objetos correspondentes existem no bucket `imagens-publicas`. O archive de banco contém URLs e metadados, mas não bytes de arquivos. Para manter essas imagens, ou o Storage do projeto antigo permanece acessível via configuração separada da nova `DB_URL`, ou os seis arquivos precisarão de transferência aprovada para o projeto novo. Nenhum objeto foi exportado, copiado ou alterado. Os outros objetos permanecem no projeto antigo e fora do banco ativo seletivo.

### Ordem de cutover (planejada, não executada)

1. Obter autorização para usar um projeto Supabase de staging compatível; nenhum recurso pago foi criado.
2. Restaurar o archive full em um ambiente Supabase isolado, confirmar extensão/roles/RLS, e só prosseguir se a restauração completar e os dados forem validados.
3. No banco clean, importar schema-only de `public` e suas funções/triggers/policies; os schemas gerenciados `auth`, `storage`, `realtime` e `vault` vêm do Supabase, não do dump de dados.
4. Provisionar o marcador do projeto clean, rodar o export seletivo com uma contagem de origem atualizada, depois importar CSVs mantendo IDs e reposicionar as três sequences.
5. Executar [porto-ajuda-clean-validation.sql](./porto-ajuda-clean-validation.sql), iniciar Spring Boot em staging, testar autenticação com re-login, RBAC, ONGs, FKs/RLS, endpoints e os seis objetos Storage referenciados.
6. Somente após revisão e autorização separadas, mudar a variável Railway `DB_URL`. Decidir separadamente se `SUPABASE_URL`/chave permanecem no projeto antigo para Storage ou se os seis objetos serão transferidos com aprovação.
7. Fazer smoke tests; em falha, restaurar a conexão à origem preservada. Nenhuma variável Railway foi modificada.

## Dependências de chave estrangeira e triggers relevantes

- `oscs` é referenciada por `doacoes`, `donation_campaigns`, `moderation_appeals`, `moderation_point_ledger`, `moderation_point_restrictions`, verificações, `osc_causas`, `osc_membros`, `osc_ods`, `post` e `stripe_accounts`. Várias relações usam `NO ACTION` ou `RESTRICT`; `historico_status_osc.id_osc` usa `SET NULL`.
- `post` é referenciado por `doacoes`, `post_causas` e `vagas_voluntariado`; `vagas_voluntariado` é referenciada por `candidaturas_voluntariado`.
- `moderation_appeals` e `moderation_point_ledger` referenciam `content_report_review_history` com `RESTRICT`; o ledger também referencia recurso com `RESTRICT`.
- O trigger `prevent_reported_content_delete()` protege exclusão de OSC e post com histórico de denúncia; há 55 ONGs com revisão de denúncia, incluindo 53 fora do conjunto protegido. Há 51 posts com revisão, incluindo 50 de outras ONGs.
- A cadeia de verificação usa diversas FKs `RESTRICT` entre aplicações, submissões, evidências, eventos e jobs. Não há eventos de descarte/retention approval registrados nas tabelas correspondentes.
- Mensagens e eventos de suporte são append-only e ligados às conversas por FK `RESTRICT`.

O banco possui 58 tabelas base em `public`. A consulta de inventário listou todas as FKs visíveis nos schemas de aplicação; nenhuma FK em `auth`, `storage`, `realtime` ou `vault` foi retornada para essa conexão. `auth` e `storage` continuam fora do escopo de DML.

## Backup e restauração

**Prontidão atual: incompleta.** O archive está fora do OneDrive/Git, numa pasta com herança de ACL desativada e uma única regra de acesso ao usuário atual. Criptografia em nível de volume/arquivo não foi confirmada. O servidor de origem é PostgreSQL 17.11; o `pg_dump`/`pg_restore` local é 18.6. O restore local falhou por falta de `supabase_vault`; Docker e Supabase CLI não estão instalados. O archive cobre o banco lógico, mas não inclui definições globais/senhas de roles do cluster; os owners/ACLs dependem de roles presentes no destino. Também não consegui consultar a lista remota de backups nem confirmar PITR/plano pelo painel. A disponibilidade de backups automáticos depende do plano; o Supabase os exibe em **Database → Backups**. Backups do banco não incluem objetos do Storage. Consulte [Supabase — Database Backups](https://supabase.com/docs/guides/platform/backups) e [Supabase — Restore Dashboard backup](https://supabase.com/docs/guides/platform/migrating-within-supabase/dashboard-restore).

Procedimento que precisa ser confirmado pelo responsável do projeto antes de aprovar a limpeza:

1. No painel do projeto correto, confirmar um snapshot anterior à limpeza, registrar referência/horário e retenção disponível; confirmar se PITR está habilitado.
2. Baixar uma cópia lógica quando disponível ou usar a restauração do painel; idealmente restaurar primeiro em um projeto Supabase separado e validar contas/ONGs. O restore no projeto original substitui o estado atual e causa indisponibilidade.
3. Confirmar que a restauração recupera banco e credenciais necessárias; armazenar separadamente os objetos do Storage, pois snapshot do banco não restaura arquivos apagados depois dele.
4. Só então registrar referência do backup restaurável e autorização explícita no preflight do script.

O archive local e sua listagem foram validados, mas o ensaio de restauração compatível não foi concluído. Portanto, **rollback não está pronto e não se deve iniciar exclusão**. O teste local está parado e sem objetos de usuário; o banco de origem não foi alterado.

## Arquivos preparados

- Script PostgreSQL somente leitura para atualizar o inventário sem alterar dados: [porto-ajuda-test-data-cleanup.sql](./porto-ajuda-test-data-cleanup.sql).
- Este relatório de pré-visualização: [porto-ajuda-test-data-cleanup-preview-2026-11-25.md](./porto-ajuda-test-data-cleanup-preview-2026-11-25.md).
- Exportação seletiva CSV, ainda não executada (inclui password hashes em pasta local protegida): [porto-ajuda-selective-export.psql](./porto-ajuda-selective-export.psql).
- Importação condicionada a marcador de ambiente novo e schema vazio: [porto-ajuda-selective-import.psql](./porto-ajuda-selective-import.psql).
- Exportação somente de schema público, para funções/triggers/RLS/constraints, não executada: [porto-ajuda-schema-export.ps1](./porto-ajuda-schema-export.ps1).
- Importação de schema no projeto staging, sem `--clean` e protegida por referência do projeto: [porto-ajuda-schema-import-staging.ps1](./porto-ajuda-schema-import-staging.ps1).
- Marcador temporário exclusivamente para o novo staging: [porto-ajuda-staging-marker-template.psql](./porto-ajuda-staging-marker-template.psql).
- Verificação somente leitura do destino: [porto-ajuda-clean-validation.sql](./porto-ajuda-clean-validation.sql).

Todos os scripts de exportação/importação estão apenas preparados; nenhum CSV foi criado. O diretório C:/Users/MarBrasil/AppData/Local/PortoAjuda/ProtectedBackups/selective-export-20261125 foi criado com ACL somente para o usuário atual e permanece vazio. Nenhum script de importação/schema foi executado. O plano precisa de nova revisão depois que o backup for restaurado em staging compatível, o evento Stripe for classificado e houver autorização para o destino. Não execute em produção nem na origem.
