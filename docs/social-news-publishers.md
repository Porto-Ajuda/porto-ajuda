# Auditoria multi-publicador das notícias sociais

Data da verificação técnica: 1º de dezembro de 2026. A consulta foi somente de leitura. Nenhuma notícia foi persistida, nenhuma migração foi executada e nenhuma coleta real de banco foi iniciada.

## Regra de decisão

Um site público, uma resposta HTTP 200, um RSS acessível ou um `robots.txt` permissivo não constituem licença de republicação. O registro central em `SocialNewsPublisherRegistry` mantém decisões separadas por publicador. Para a coleta automática, o host e a URL exata do feed precisam constar do registro, o uso de texto precisa estar expressamente permitido e a URL do artigo precisa permanecer no host autorizado. A imagem é verificada separadamente; só a Agência Brasil tem regra automática de fotografias neste momento.

## Inventário de publicadores

| Publicador | Descoberta oficial e resultado técnico | Política de conteúdo, imagem e atribuição | Modo / decisão atual |
| --- | --- | --- | --- |
| Agência Brasil | Seis feeds oficiais; todos responderam HTTP 200 e XML/RSS nesta captura. | Reprodução jornalística permitida com crédito Agência Brasil; conteúdo de agência parceira excluído. Imagens só se autoria/crédito e autorização forem comprovados. | `LICENSED_REPRODUCTION`; habilitada. |
| Agência Câmara | A página oficial anuncia 21 RSS. Quatro feeds temáticos configurados responderam HTTP 200/XML. | Notícias podem ser reproduzidas com crédito Agência Câmara. Fotografias do banco institucional exigem o crédito próprio; RSS/HTML não autoriza automaticamente cada imagem. | `LICENSED_REPRODUCTION`; habilitada para texto; imagens sempre recusadas. |
| Agência Senado | Feed oficial `https://www12.senado.leg.br/noticias/feed/todasnoticias/RSS`, HTTP 200, XML, 15 itens. | A política libera reprodução sem descaracterização, citando Agência Senado e autor. O feed lido não traz autoria textual e o modelo atual não persiste o autor do artigo separadamente. Fotografias têm crédito separado. | `LICENSED_REPRODUCTION` condicional; desativada da descoberta até resolver autoria textual e filtrar áudio/vídeo. |
| Ministério da Saúde | A página oficial anuncia feeds `/noticias/noticias/RSS`, `/rss.xml` e `/atom.xml`; os três responderam HTTP 200/Atom. O feed RSS trouxe 15 itens. Uma página candidata do artigo retornou HTTP 403 no teste seguro. | A licença geral encontrada na área RSS do gov.br não foi considerada autorização suficiente para reproduzir as notícias e anexos editoriais do Ministério; autoria de terceiros não é identificável só pelo feed. | Somente referência editorial manual após revisão de termos; coleta automática desativada por direitos não comprovados e 403 na validação de página. |
| MDHC | Página oficial de notícias respondeu 200. O endpoint RSS testado `/assuntos/noticias/noticias/RSS` respondeu 404. API/feed oficial não confirmado. | Não foi localizada licença aplicável que permita republicação automatizada das notícias. | Referência manual candidata; coleta automática desativada. |
| MDS | Página oficial de notícias respondeu 200. `?format=feed&type=rss` respondeu 200, mas `Content-Type: text/html`, não é feed. | Permissão específica para republicar notícias e imagens não foi localizada. | Referência manual candidata; coleta automática desativada. |
| Fiocruz / Agência Fiocruz de Notícias | Página institucional identificada; não foi confirmado RSS/Atom ou API oficial utilizável para notícias nesta auditoria. Políticas encontradas para unidades específicas não são extrapoladas à Agência nacional. | Não há autorização nacional de republicação/imagens verificada. | Referência manual candidata; coleta desativada até confirmar feed e licença nacionais. |
| Ipea | Portal institucional identificado; não foi confirmado feed/API oficial para notícias. A CC BY 4.0 da revista PPP cobre a revista, não o portal de notícias do Ipea. | Política geral aplicável às notícias e imagens não confirmada. | Referência manual candidata; coleta desativada. |
| Agência SP | Página oficial respondeu 200; nenhuma URL de feed oficial foi anunciada no HTML inicial verificado. Feed mencionado por terceiros não foi adotado. | Política de republicação e imagens não localizada. | Referência manual candidata; coleta desativada. |
| Prefeitura de Santos | Página oficial respondeu 200; não foi localizado feed oficial no HTML inicial consultado. | Não foi encontrada licença geral de republicação. A política de um portal municipal distinto (IPREV) não foi aplicada à Prefeitura. | Referência editorial manual já existente; sem coleta automática. |
| Prefeitura de São Vicente | Página oficial respondeu 200; nenhum feed oficial confirmado. | Reutilização de texto/imagem não autorizada por evidência encontrada. | Referência manual; coleta desativada. |
| Prefeitura de Praia Grande | Página oficial respondeu 200; nenhum feed oficial confirmado. | Reutilização de texto/imagem não autorizada por evidência encontrada. | Referência manual; coleta desativada. |
| Prefeitura de Guarujá | Página oficial respondeu 200; nenhum feed oficial confirmado. | Reutilização de texto/imagem não autorizada por evidência encontrada. | Referência manual; coleta desativada. |
| Prefeitura de Cubatão | O site oficial linka `https://cubatao.sp.gov.br/feed/`, HTTP 200/RSS, 10 itens. | A existência do feed não comprovou licença de republicação de textos ou imagens. | Referência manual; feed automático desativado. |
| Prefeitura de Bertioga | Página oficial respondeu 200; nenhum feed oficial confirmado. | Reutilização não autorizada por evidência encontrada. | Referência manual; coleta desativada. |
| Prefeitura de Mongaguá | A página oficial aponta para `https://ecrie20.com.br/mongagua.sp.gov.br/feed.xml`, HTTP 200/XML, 30 itens. O feed está hospedado em terceiro. | A ligação oficial não autoriza o host externo nem republicação de texto/imagem. O host do feed não foi incluído na allowlist. | Referência manual; coleta desativada por domínio externo e falta de licença. |
| Prefeitura de Itanhaém | O site oficial linka `https://www.itanhaem.sp.gov.br/feed/`, HTTP 200/RSS, 10 itens. | O feed acessível não prova autorização de republicação. | Referência manual; feed automático desativado. |
| Prefeitura de Peruíbe | Página oficial respondeu 200; nenhum feed oficial confirmado. | Reutilização não autorizada por evidência encontrada. | Referência manual; coleta desativada. |
| G1 Nacional | Endereço oficial identificado. Não foi confirmado endpoint de RSS/APIs oficial que cubra o conteúdo requerido e a edição nacional. Feed de diretório externo não foi usado. | Política compatível com reprodução automatizada deste produto não foi confirmada. Fotos podem ser de terceiros. | Sem integração; referências manuais exigem revisão de termos e texto independente. |
| G1 Santos e Região | Página regional oficial identificada; feed oficial específico e direitos para esta agregação não foram confirmados. | Conteúdo pode incluir material de parceiros do grupo. Imagens sem licença individual não podem ser reutilizadas. | Sem integração; referência manual somente após validação editorial e dos termos. |
| A Tribuna | Portal e termos oficiais consultados; nenhum RSS/API com licença aplicável foi confirmado. | Termos vedam copiar, reproduzir ou alterar conteúdo próprio ou de usuários, total ou parcialmente, sem autorização expressa do titular. Imagens também exigem autorização. | Automação desativada; somente link/referência independente após análise dos termos para cada uso. |
| UOL Notícias | Portal e aviso de direitos autorais oficiais consultados; nenhum feed licenciado confirmado. Não foi feita raspagem de páginas. | Uso pessoal/consulta; reprodução/armazenamento para terceiros requer permissão escrita. Termos proíbem spiders/mineração automatizados. | Automação proibida sem permissão; não integrada. Referências manuais não armazenam trechos. |
| CNN Brasil | Portal identificado; feed ou licença de republicação não confirmados. | Termos localizados exigem autorização prévia e expressa para reprodução/distribuição; fotografias exigem autorização de seus titulares. | Sem automação. Link editorial independente só após validação específica. |
| R7 | Termos oficiais consultados; nenhum feed de notícias com licença de reutilização foi confirmado. | A reutilização de conteúdo de terceiros exige autorização; os termos encontrados não autorizam a replicação automatizada deste sistema. | Sem automação; não integrada. |
| BBC News Brasil | A documentação oficial da BBC descreve RSS/API de sindicância, mas RSS empresarial requer permissão/licença de metadados. | As regras de business use exigem licença para metadados e permissão para RSS; o Porto Ajuda é uma organização, não uso pessoal. Imagens exigem direitos separados. | Desativada até obter licença comercial/organizacional. |
| Folha de S.Paulo | Portal oficial e termos consultados. Não foi encontrado feed autorizado para este uso; conteúdo possui limite de acesso/paywall. | Termos vedam reprodução total ou parcial sem autorização escrita da Folhapress; acesso gratuito é limitado. | Sem automação; referência independente não extrai texto nem contorna paywall. |
| Estadão | Portal e condições oficiais de assinatura consultados; feed público licenciado não confirmado. | Condições de assinatura vedam redistribuição, reprodução, armazenamento e uso como clipping dos conteúdos Estadão; conteúdo pode ser de fornecedores. | Sem automação; referência manual apenas após autorização/avaliação específica. |

## Feeds habilitados e políticas oficiais

### Agência Brasil

Feeds configurados: `direitos-humanos`, `educacao`, `saude`, `meio-ambiente`, `cultura` e `geral` sob `https://agenciabrasil.ebc.com.br/rss/`. A licença oficial permite reprodução de conteúdo jornalístico com crédito, mas exclui material de agências parceiras sem permissão própria: <https://www.gov.br/pt-br/servicos/acessar-noticias-em-tempo-real-gratuitamente>.

### Agência Câmara

Feeds configurados:

- `https://www.camara.leg.br/noticias/rss/dinamico/DIREITOS-HUMANOS`
- `https://www.camara.leg.br/noticias/rss/dinamico/ASSISTENCIA-SOCIAL`
- `https://www.camara.leg.br/noticias/rss/dinamico/SAUDE`
- `https://www.camara.leg.br/noticias/rss/dinamico/MEIO-AMBIENTE`

A página oficial apresenta os feeds temáticos e seu uso em agregadores: <https://www2.camara.leg.br/agencia/assinarRSS.html>. A Câmara permite reprodução das notícias com citação da fonte e informa que fotografias de seu Banco de Imagens podem ser usadas com o crédito fotógrafo/Câmara: <https://www2.camara.leg.br/comunicacao/assessoria-de-imprensa/guia-para-jornalistas/noticias-e-fotografias>. Os feeds foram selecionados para temas sociais; a triagem ainda rejeita conteúdo sem data/geografia/relevância verificadas. `X-Frame-Options: SAMEORIGIN` foi observado para artigo Câmara; o leitor usa link externo, sem alterar headers.

### Agência Senado (não habilitada)

Feed observado: <https://www12.senado.leg.br/noticias/feed/todasnoticias/RSS>, HTTP 200/XML, 15 itens no probe. A Política de Uso permite reproduzir matérias/fotografias sem descaracterizar, citando a Agência Senado e o autor: <https://www12.senado.leg.br/assessoria-de-imprensa/noticias/politica-de-uso>. O feed observado mistura áudio e notícias e não traz autor textual; a aplicação não persiste o autor do artigo separadamente. O HTML apresentou `X-Frame-Options: SAMEORIGIN` e `frame-ancestors 'self' *.senado.gov.br *.senado.leg.br`. Permanecerá desativado até um fluxo que valide/registre a autoria textual e filtre áudio/vídeo sem ampliar indevidamente o esquema.

## Resultado do dry-run real

O teste opt-in `SocialNewsMultiPublisherLiveDryRunTest` realizou 10 GETs de feed (6 Agência Brasil, 4 Câmara) e 51 GETs das páginas originais; tempo total observado: 19,6 s. As respostas foram analisadas em memória e nenhum banco foi conectado.

| Medida | AB somente | AB + Câmara |
| --- | ---: | ---: |
| Feeds consultados | 6 | 10 |
| Itens que passaram parsing/data/feed | 60 | 89 |
| URLs canônicas únicas nos feeds | 60 | 87 |
| URLs repetidas entre feeds | 0 | 2 |
| Candidatos sociais classificados | 39 | 51 |
| Candidatos que passaram a verificação de geografia/data/social na página original | 7 | 7 |
| Salvos/duplicatas contra banco | Não consultado | Não consultado; persistência proibida no dry-run |

Os 12 candidatos classificados da Câmara foram rejeitados na verificação final: 9 sem evidência geográfica suficiente e 3 sem data original verificável. Os 39 candidatos AB resultaram em 7 elegíveis; as rejeições restantes foram por geografia não confirmada (5), iniciativa social insuficiente (9), relevância social (15), evidência geográfica inconsistente (2) e artigo estrangeiro (1). Nenhuma validação foi relaxada para alcançar 25.

Na mesma captura, os sete candidatos que passaram a validação completa (título, URL canônica original, data, recorte geográfico, causa) foram:

| Título verificado | Data de publicação | Fonte e localização | Causa | Pontuação social / total | Imagem |
| --- | --- | --- | --- | ---: | --- |
| Em encontro com Lula, estudantes destacam programas de acesso a ensino | 27/11/2026 | Agência Brasil · Brasil | Educação | 45 / 67 | Foto autorizada |
| Pé-de-Meia: nascidos em novembro e dezembro recebem 8ª parcela | 30/11/2026 | Agência Brasil · Brasil | Educação | 45 / 79 | Foto autorizada |
| Selo Não é Não é Mulheres Seguras é lançado hoje em bares brasileiros | 27/11/2026 | Agência Brasil · Brasil | Mulheres | 45 / 67 | Foto autorizada |
| Guia orienta estados e municípios a acolher migrantes e refugiados | 27/11/2026 | Agência Brasil · Brasil | Direitos humanos e cidadania | 45 / 66 | Foto autorizada |
| Atlas explica cadeia de exclusões que perpetuou desigualdade racial | 30/11/2026 | Agência Brasil · Brasil | Crianças e adolescentes (classificação textual do sistema) | 45 / 80 | Foto autorizada |
| Lideranças comunitárias discutem saberes tradicionais | 28/11/2026 | Agência Brasil · Aracaju/SE | Assistência social | 45 / 75 | Fallback ilustrativo |
| Estados fazem Dia D contra dengue, zika e chikungunya | 28/11/2026 | Agência Brasil · Brasil | Saúde | 35 / 61 | Foto autorizada |

Links originais desta captura: [estudantes e programas de acesso ao ensino](https://agenciabrasil.ebc.com.br/educacao/noticia/2026-11/em-encontro-com-lula-estudantes-destacam-programas-de-acesso-ensino), [Pé-de-Meia](https://agenciabrasil.ebc.com.br/educacao/noticia/2026-11/pe-de-meia-nascidos-em-novembro-e-dezembro-recebem-8a-parcela), [Selo Não é Não](https://agenciabrasil.ebc.com.br/direitos-humanos/noticia/2026-11/selo-nao-e-nao-mulheres-seguras-e-lancado-hoje-em-bares-brasileiros), [acolhimento de migrantes](https://agenciabrasil.ebc.com.br/direitos-humanos/noticia/2026-11/guia-orienta-estados-e-municipios-acolher-migrantes-e-refugiados), [atlas sobre desigualdade racial](https://agenciabrasil.ebc.com.br/direitos-humanos/noticia/2026-11/atlas-explica-cadeia-de-exclusoes-que-perpetuou-desigualdade-racial), [saberes tradicionais](https://agenciabrasil.ebc.com.br/cultura/noticia/2026-11/liderancas-comunitarias-discutem-saberes-tradicionais) e [Dia D contra arboviroses](https://agenciabrasil.ebc.com.br/saude/noticia/2026-11/estados-fazem-dia-d-contra-dengue-zika-e-chikungunya). O rótulo de causa “Crianças e adolescentes” no Atlas requer revisão editorial se o item for considerado para publicação; o sistema não altera o texto/fato do título.

Imagens AB: 27 avaliações autorizadas (crédito EBC verificável), 6 recusadas por direitos incertos e 8 por autoria de terceiro. Imagens de Câmara: 24 avaliações recusadas por política de imagem não verificada. São avaliações de candidatos extraídos de RSS e páginas; não representam necessariamente 41 fotografias únicas. Não houve URL de imagem Câmara autorizada nesta captura. Os itens sem imagem aprovada usam ilustração de categoria, sem crédito fotográfico.

O dry-run levou 38,6 s: 10 requests de feed e 51 requests às páginas originais (61 no total). Duas URLs repetidas apareceram em feeds da Agência Câmara e foram reduzidas a uma ocorrência. Não foi consultado o histórico persistido, portanto a comparação com artigos existentes e o número final que realmente seria inserido permanecem desconhecidos. A restrição única do banco e a deduplicação por URL/hash/título/descrição, causa, data e região continuam ativas durante uma coleta real.

## Limites técnicos e operacionais

- Um item só é buscado na página original depois de passar pela triagem local; artigos sem data ou geografia verificáveis são rejeitados.
- Concorrência de busca é 1; 240 segundos é limite geral; no máximo 10 feeds e até 150 páginas candidatas verificadas por execução. A execução real pode terminar com menos de 25 novas notícias.
- Nenhum `ETag`/cache de feed é configurado; não se presume permissão para cache além do necessário à execução efêmera.
- O registro de refresh existente armazena métricas agregadas por publicador no JSON `rejection_counts`; não foi adicionada migration nem histórico de timestamp por feed. O painel informa estatísticas da última execução, não um histórico independente permanente por source.
- A Câmara bloqueia iframe de outra origem com `X-Frame-Options: SAMEORIGIN`; o link original permanece disponível. O iframe do Senado é igualmente proibido por XFO/CSP.
- Saúde/MDS/MDHC, municípios com feed e comerciais permanecem desativados; nenhum acesso automatizado foi feito a fontes com restrição explícita ou licença ausente.
- O scheduler local está configurado, mas esta tarefa não iniciou aplicação nem disparou refresh. Uma reinicialização normal poderá começar a coletar das fontes aprovadas nos próximos horários programados.

## Configuração efetiva do `.env` local

`SOCIAL_NEWS_ENABLED=true`; `SOCIAL_NEWS_WORKER_ENABLED=true`; `SOCIAL_NEWS_DISCOVERY_MODE=rss`; `SOCIAL_NEWS_NONCOMMERCIAL_REUSE_CONFIRMED=true` (aplicável só à Agência Brasil); 10 feeds (6 AB + 4 Câmara); `SOCIAL_NEWS_REFRESH_CRON=0 0 6,18 * * *`; timezone fixa `America/Sao_Paulo`; `SOCIAL_NEWS_MAX_NEW_ARTICLES=25`; `SOCIAL_NEWS_MAX_CANDIDATES=150`; `SOCIAL_NEWS_MAX_FEED_SOURCES=10`; `SOCIAL_NEWS_MAX_FEED_ITEMS=300`; `SOCIAL_NEWS_MAX_EXECUTION_SECONDS=240`; idade máxima 7 dias; relevância social mínima 30/50. As propriedades possuem os nomes reais consumidos por `application.properties` e `SocialNewsRefreshService`.

Nenhuma variável de produção foi tocada. Não há migration proposta para esse lote; autor textual do Senado exigiria migração apenas se esse publicador for aprovado depois.
