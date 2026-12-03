# Curadoria de notícias sociais

## Cobertura e classificação geográfica

A cobertura agora aceita evidência brasileira em três prioridades: `REGIONAL` (Baixada Santista, 20 pontos geográficos), `STATE` (outros municípios/áreas estaduais identificáveis, 15 pontos) e `NATIONAL` (iniciativas nacionais ou sem município específico, 10 pontos). A geografia afeta a ordem, mas não substitui a relevância social mínima. Municípios, estados e abrangência nacional só são preenchidos quando há evidência na publicação original; sem município conhecido, o campo permanece vazio.

A elegibilidade é independente da ordem de exibição: exige fonte autorizada, data original verificada dentro de sete dias, geografia brasileira confirmada por contexto de localização (uma menção incidental, como “horário de Brasília”, não define a UF), relevância social mínima configurável de 30/50, evidência de uma iniciativa/serviço/ação concreta no título, descrição ou início do texto original, ausência de duplicata e ausência de bloqueio administrativo. Menções incidentais a uma causa ou estatísticas sobre um grupo não bastam. A causa exibida também é recalculada priorizando título, descrição e lead da publicação original sobre a categoria sugerida pelo RSS. A relevância social é calculada por causa confirmada (20), iniciativa/serviço concreto (15), grupo beneficiado (10) e acesso, participação ou benefício direto (5). A pontuação total só ordena artigos elegíveis: relevância social até 50, recência decrescente de 30 até zero ao longo de sete dias e geografia 20/15/10 para Baixada Santista, restante de São Paulo e demais estados/iniciativas nacionais. Não existe corte de publicação pela soma total. O feed mostra até dez itens.

RSS/Atom enumerado por publicador → parser XML seguro → filtro de sete dias → triagem social determinística de até 150 itens com distribuição round-robin entre publicadores → verificação HTTPS da página original, geografia/data/causa → deduplicação e persistência insert-only de até 25 artigos → JSON/RSS público e página `/iniciativas`. A coleta é sequencial (concorrência 1), limitada a dez feeds/300 itens por feed e a 240 segundos no total; falhas de um feed não interrompem os demais.

Quando o horário visível de publicação fornecido pela própria página contradiz metadados estruturados defeituosos, a validação usa a data apresentada no texto da página em `America/Sao_Paulo` e exige que ela coincida com o RSS. Sem uma data visível ou metadado consistente, a notícia continua rejeitada.

## Fontes e direitos

| Feed | Verificação técnica | Limite de uso |
| --- | --- | --- |
| `https://agenciabrasil.ebc.com.br/rss/direitos-humanos/feed.xml` | RSS oficial, HTTP 200 | EBC permite reprodução não comercial com crédito; conteúdo de parceiro exige verificação específica. |
| `https://agenciabrasil.ebc.com.br/rss/educacao/feed.xml` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://agenciabrasil.ebc.com.br/rss/saude/feed.xml` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://agenciabrasil.ebc.com.br/rss/meio-ambiente/feed.xml` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://agenciabrasil.ebc.com.br/rss/cultura/feed.xml` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://agenciabrasil.ebc.com.br/rss/geral/feed.xml` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://www.camara.leg.br/noticias/rss/dinamico/DIREITOS-HUMANOS` | RSS oficial, HTTP 200 | Notícias podem ser reproduzidas com crédito; fotografias ficam fora até autorização individual. |
| `https://www.camara.leg.br/noticias/rss/dinamico/ASSISTENCIA-SOCIAL` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://www.camara.leg.br/noticias/rss/dinamico/SAUDE` | RSS oficial, HTTP 200 | Mesmas condições. |
| `https://www.camara.leg.br/noticias/rss/dinamico/MEIO-AMBIENTE` | RSS oficial, HTTP 200 | Mesmas condições. |

A lista oficial de feeds da Agência Brasil é mantida em <https://agenciabrasil.ebc.com.br/feed/>; a política específica de reprodução está em <https://www.gov.br/pt-br/servicos/acessar-noticias-em-tempo-real-gratuitamente>. Para a Agência Câmara, a página oficial anuncia 21 RSS e explica seu uso por agregadores: <https://www2.camara.leg.br/agencia/assinarRSS.html>; seu Guia para Jornalistas autoriza reprodução de notícias com fonte e reserva uso de fotos às imagens do banco próprio com crédito: <https://www2.camara.leg.br/comunicacao/assessoria-de-imprensa/guia-para-jornalistas/noticias-e-fotografias>. O sistema aceita texto apenas dos dois publicadores enumerados no registro; imagens de Câmara são sempre recusadas até autorização individual. A auditoria completa, incluindo fontes desativadas, está em [docs/social-news-publishers.md](./social-news-publishers.md).

`SOCIAL_NEWS_NONCOMMERCIAL_REUSE_CONFIRMED` se aplica somente à autorização não comercial da Agência Brasil; ele não libera qualquer outro domínio. No `.env` local, a organização já confirmou esse uso e também ativou o worker; os demais ambientes continuam desligados por padrão. A Câmara é autorizada por uma regra separada no registro do publicador. Nenhum feed governamental ou comercial sem licença compatível foi habilitado.

## Referências editoriais

O fluxo administrativo `REFERENCE_ONLY` permanece manual: não busca o URL informado, não copia artigo e não permite hotlink sem autorização específica. Agora aceita abrangência regional, estadual ou nacional; município e UF podem ficar em branco quando não forem identificáveis. O editor precisa confirmar manualmente a publicação original, a data, a geografia, os termos, a pertinência social e o texto editorial independente. A gravação continua auditada e sujeita a duplicidade, expiração e bloqueio administrativo.

## Migrações

A migração geográfica aditiva `../backend/src/main/resources/db/manual/20261130_social_news_z_national_geography.sql` deve ser revisada e aplicada manualmente depois de `../backend/src/main/resources/db/manual/20261130_social_news_reference_only.sql`. Ela torna município opcional para escopos estadual/nacional, adiciona escopo, UF e pontuação social, substitui o antigo check de município e cria índice de ordenação. Os novos campos ficam `NULL` nos registros históricos; não há atualização ou geografia inferida para notícias já existentes. Nenhuma migração é executada pela aplicação.

## Configuração segura

```env
SOCIAL_NEWS_ENABLED=false
SOCIAL_NEWS_WORKER_ENABLED=false
SOCIAL_NEWS_DISCOVERY_MODE=rss
SOCIAL_NEWS_FEED_URLS=https://agenciabrasil.ebc.com.br/rss/direitos-humanos/feed.xml,https://agenciabrasil.ebc.com.br/rss/educacao/feed.xml,https://agenciabrasil.ebc.com.br/rss/saude/feed.xml,https://agenciabrasil.ebc.com.br/rss/meio-ambiente/feed.xml,https://agenciabrasil.ebc.com.br/rss/cultura/feed.xml,https://agenciabrasil.ebc.com.br/rss/geral/feed.xml,https://www.camara.leg.br/noticias/rss/dinamico/DIREITOS-HUMANOS,https://www.camara.leg.br/noticias/rss/dinamico/ASSISTENCIA-SOCIAL,https://www.camara.leg.br/noticias/rss/dinamico/SAUDE,https://www.camara.leg.br/noticias/rss/dinamico/MEIO-AMBIENTE
SOCIAL_NEWS_NONCOMMERCIAL_REUSE_CONFIRMED=false
SOCIAL_NEWS_REFRESH_CRON=0 0 6,18 * * *
SOCIAL_NEWS_MAX_NEW_ARTICLES=25
SOCIAL_NEWS_MAX_CANDIDATES=150
SOCIAL_NEWS_MAX_FEED_SOURCES=10
SOCIAL_NEWS_MAX_FEED_ITEMS=300
SOCIAL_NEWS_MAX_EXECUTION_SECONDS=240
SOCIAL_NEWS_MAX_AGE_DAYS=7
SOCIAL_NEWS_MIN_SOCIAL_RELEVANCE=30
```

Os defaults do código permanecem desativados. No `.env` local confirmado, as flags `SOCIAL_NEWS_ENABLED` e `SOCIAL_NEWS_WORKER_ENABLED` estão `true`, as seis fontes AB e quatro feeds Câmara estão configurados, e o cron `0 0 6,18 * * *` usa `America/Sao_Paulo`. A última mudança não executou coleta nem reiniciou o backend; após reiniciá-lo, o próximo ciclo será o agendamento normal. Não houve refresh persistente nesta validação. O endpoint administrativo `GET /admin/social-news/publishers` mostra configuração e estatísticas por fonte.

## Histórico público e paginação

A janela de sete dias limita **novas descobertas e novas referências**, não retenção. Artigos com status `PUBLISHED` permanecem no histórico público; `expires_at` é mantido por compatibilidade e não é filtro de exibição. Refresh é somente insert-only, não substitui a coleção e para após no máximo 25 novos artigos aceitos. Restrições únicas sobre URL canônica e hash continuam protegendo duplicatas em todo o histórico; comparação de título/descrição, causa, data e região cobre candidatos recentes entre publicadores. `HIDDEN` e `BLOCKED` permanecem para auditoria e nunca aparecem no catálogo público.

`GET /noticias-sociais?page=0&size=10` retorna `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`, `hasPrevious` e `snapshotAt`. `size` varia de 1 a 10; o padrão é 10. O banco pagina por `published_at DESC, id DESC`. O `snapshotAt` retornado deve ser reenviado nas páginas seguintes; ele limita os resultados a registros criados até o início da navegação, evitando que inserções novas desloquem os offsets. Mudanças de moderação continuam removendo imediatamente o artigo da visão pública.

O RSS usa uma consulta separada e continua limitado aos dez itens publicados mais recentes. O índice parcial cronológico `ix_noticias_sociais_public_chronological` é aditivo; o índice de ranking `ix_noticias_sociais_public_rank` e os índices anteriores permanecem. As migrations corrigidas não são executadas pela aplicação.
