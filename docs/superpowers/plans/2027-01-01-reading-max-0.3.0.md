# Reading Max 0.3.0 — imagens da edição, estante e experiência de leitura

> Execução futura por etapas com `superpowers:executing-plans`. Cada etapa termina com verificação, Conventional Commit, envio ao GitHub e registro na [issue #3](https://github.com/brunoproencadev/reading-max/issues/3).

**Objetivo.** Levar a quantidade de exemplares físicos sem capa ou sem lombada original o mais perto possível de zero, em toda a biblioteca. Recuperar as duas faces de edições já cadastradas e usar o mesmo processo nos novos cadastros. A mesma edição alimenta estante, detalhe, widgets e Story.

**Arquitetura.** Preservar Kotlin, Compose, Room, Coil e RemoteViews. Separar busca de metadados, resolução de arte e composição das prateleiras. Reutilizar as faces do livro entre superfícies, com enquadramento específico para cada uma. Os planos de leitura continuam usando os cálculos locais.

**Base.** Android 0.2.0, merge `3a3de21` pelo [PR #2](https://github.com/brunoproencadev/reading-max/pull/2). O [guia Android](../../android.md) registra o estado de partida. A seção abaixo descreve os requisitos da nova versão.

## Leitura das referências

| Referência | Aplicação no Reading Max |
| --- | --- |
| Estante atual em Android | O modo Mista alterna frentes e lombadas por posições fixas, com espaços largos. Algumas lombadas são etiquetas geradas. Aproximar os volumes, variar largura e altura e compor por livro. |
| Estante compacta de referência | Usar uma frente em destaque e sequências de lombadas de espessuras variadas, alinhadas pela base. Oferecer agrupamento por leitura como opção. Preservar a identidade, os destinos e os controles do Reading Max. |
| Captura do widget | A mensagem “Conteúdo privado” indica que a vista exibida é a de privacidade. A captura não confirma se o ajuste foi intencional, herdado ou se o launcher reteve uma atualização antiga. Tratar esses casos separadamente. |
| Vídeo, abertura e primeiros 30 s | Apresentar o benefício com uma estante do próprio Reading Max. Dar uma decisão principal por tela, seleção visível e acesso fácil a voltar. Usar contraste entre papel, verde e luz quente e as fontes já adotadas. |
| Vídeo, cerca de 45–52 s e 1:05–1:18 | Dias e minutos em controles diretos. Mostrar a edição escolhida como livro, com arte e identificação claras ao retornar da câmera. |
| Vídeo, cerca de 1:26–1:36 | Fechar com um painel que mostre turno, dias, minutos, páginas e primeiro livro. A previsão aparece quando o cálculo tem dados. Preservar a possibilidade de editar e seguir sem calibrar. |
| Referência do Story | Marca pequena no alto, exemplar grande com profundidade, fundo verde escuro com luz oblíqua, título editorial e estrelas douradas. Usar o título cadastrado e priorizar a arte sem sobreposição de texto. |

## Decisões de escopo

- Android 8 em diante, interface PT-BR, biblioteca local e atualização em cima da 0.2.0. Foto aprovada e histórico sobrevivem à migração.
- A mesma coleção contém volumes com ISBNs diferentes. Uma reedição da mesma obra também pode trazer outra arte. Só preencher automaticamente uma face que tenha vínculo comprovado com a edição e com o tipo de imagem.
- Priorizar serviços que acrescentem capas verificáveis, com consulta sob demanda. Separar permissão para exibir, guardar offline e exportar. Uma imagem da capa disponível para consulta pode ter condições diferentes no arquivo compartilhado.
- Cobrir o acervo inteiro, incluindo os registros anteriores à atualização e livros sem ISBN. Usar ISBNs brasileiros de várias editoras na amostra de teste. Proteger os dados locais, consultar só ISBN ou texto autorizado pelo leitor, manter credenciais de serviço fora do APK e do Git.
- Preservar frentes e lombadas fotografadas pelo leitor. Um dado manual aprovado tem precedência sobre o catálogo. O JSON atual continua excluindo arquivos de imagem. Valores novos de personalização precisam de padrão compatível com o backup antigo.
- Refazer a composição e a hierarquia com elementos próprios do Reading Max. As imagens e o vídeo fornecidos servem à revisão local.

## Meta de cobertura

- Exibir na estante o total de **exemplares físicos sem capa**, **sem lombada** e **com ambas as faces confirmadas**. Um exemplar sem nenhuma foto aparece nos dois primeiros totais. Para e-books e audiolivros, acompanhar a falta da arte de frente, pois esses formatos não têm lombada física.
- Contar uma face como coberta quando houver imagem legível da edição confirmada ou foto aprovada do exemplar. Etiqueta tipográfica, capa genérica, arte de outra edição e imagem ainda em revisão ficam nas pendências.
- Usar os mesmos exemplares para comparar antes e depois em três momentos. Medir na 0.2.0, após a busca nas fontes e após a confirmação ou captura das pendências. Mostrar quantos foram preenchidos automaticamente, quantos dependeram de foto ou escolha e quantos sobraram, com o motivo por face. Um erro transitório fica em retentativa.
- O alvo é zero faces faltantes. Uma rodada se encerra com cada pendência pesquisada ou encaminhada para confirmação, retentativa ou foto. Priorizar a próxima fonte pela quantidade de lacunas que ela pode resolver no acervo. A cobertura automática e a cobertura após a importação ou captura são medidas distintas.

## A1. Medir o acervo inteiro e criar os testes de regressão

**Arquivos.** `data/PublisherCatalog.kt`, `data/Catalog.kt`, `data/Artwork.kt`, `CatalogTest.kt` e `app/src/liveCatalog/java/br/com/readingmax/data/LiveCatalogTest.kt`. Os caminhos Kotlin neste plano são relativos a `app/src/main/java/br/com/readingmax/` ou `app/src/test/java/br/com/readingmax/`, conforme o caso.

- [ ] Usar a ficha de *O Sobrinho do Mago*, `9786560050167`, capa dura, 208 páginas. Registrar URL específica de cada face aprovada, idioma, créditos que a editora informar e data da verificação. A consulta direta da ficha por ISBN na Open Library retornou 404 no diagnóstico. A página da editora confirma o ISBN e a variante física. As duas imagens da galeria editorial têm o mesmo conteúdo, com a frente em 1.976 × 3.000 px. A BrasilAPI reconheceu o ISBN e retornou `cover_url: null`. O BAU retornou uma foto de 599 × 599 px em três quartos, com a lombada visível. Tratar a frente editorial e o recorte lateral como candidatos distintos. A foto do BAU pede conferência de legibilidade e das condições de uso antes de virar textura ou sair no Story. [Ficha HarperCollins Brasil](https://harpercollins.com.br/products/as-cronicas-de-narnia-edicao-de-luxo-o-sobrinho-do-mago-cs-lewis) · [Registro via API do BAU](https://meta.kafka.com.br/v1/editions?isbn=9786560050167).
- [ ] Testar ISBN-10 equivalente, separadores e ISBN de volume vizinho. `9786555114744` continua resolvendo a frente de *O Leão, a Feiticeira e o Guarda-Roupa*. Cada volume restante da coleção entra no mapa somente com foto e ISBN conferidos individualmente. Comparar as duas imagens com a arte da ficha. [Ficha do outro volume](https://harpercollins.com.br/collections/harperkids-educacao-fundamental-1/products/as-cronicas-de-narnia-colecao-de-luxo-o-leao-a-feiticeira-e-o-guarda-roupa-cs-lewis).
- [ ] Medir os livros existentes antes da atualização. Montar também uma amostra pública inicial de 24 casos anotados com edições brasileiras de editoras variadas, volumes de uma coleção, duas edições de *O Hobbit*, livro sem ISBN, título homônimo e formato digital com o mesmo título. Usar a amostra como regressão de catálogo, com ISBNs conferidos, imagens sintéticas nos testes normais e teste de rede opcional. Registrar acertos por face, falsos positivos, indisponibilidade, erro temporário e resultados recuperados de cache.
- [ ] Testar a resolução no cadastro e em livros da 0.2.0 de editoras diferentes, incluindo os dois ISBNs de Nárnia. Repetir com usuário que já substituiu a foto e com livro sem ISBN. A foto manual é preservada. Para um livro sem ISBN, oferecer **Confirmar edição** sem criar outro exemplar nem mexer no progresso. Usar o mapa de fichas editoriais para complementar as fontes gerais. Registrar a linha de base e o resultado na issue.
- [ ] Validar com `testDebugUnitTest`, `lintDebug` e teste conectado ao catálogo. Testar a contagem com livros sem as duas faces, só sem lombada e com imagens sintéticas de fallback. Enviar `feat(capas): mede a cobertura de imagens do acervo`.

## A2. Resolver capas em múltiplas fontes

| Fonte | Uso planejado e condições |
| --- | --- |
| Foto aprovada e editoras | Foto local primeiro. Usar registros exatos de editoras, seus catálogos públicos ou feeds autorizados por ISBN. Começar por HarperCollins e incorporar editoras brasileiras conforme a amostra indicar lacunas. A arte de box e os mockups ficam fora da frente quando não correspondem a uma face. |
| Open Library | Consultar capa registrada na edição e fallback por ISBN exato, com `default=false`. Usar os limites publicados e reaproveitar dados do catálogo. [Covers API](https://openlibrary.org/dev/docs/api/covers). |
| BrasilAPI | Aproveitar metadados e imagem quando o endpoint retornar uma fonte verificável para o ISBN e a URL for elegível. O adaptador atual consome metadados e descarta a imagem. Medir duplicação com outros provedores, pois pode agregar as mesmas fontes. [Documentação ISBN](https://brasilapi.com.br/docs#tag/ISBN). |
| Google Books | Buscar por ISBN, filtrar `industryIdentifiers`, selecionar o melhor `imageLinks` elegível e manter atribuição e link de origem. A ativação exige credencial conforme a API. Confirmar as condições de cache e exportação antes de liberar essas funções para imagens provenientes dela. [API](https://developers.google.com/books/docs/v1/using), [volume](https://developers.google.com/books/docs/v1/reference/volumes) e [atribuição](https://developers.google.com/books/branding). |
| BAU / Kafka | Prioridade na prova de cobertura brasileira. Consultar pelo ISBN exato com o endpoint documentado, verificar quais registros trazem arte ou referência oficial e medir contribuição adicional. Ativar conforme acesso e termos para exibição e reutilização. [BAU](https://bau.kafka.com.br/), [planos](https://bau.kafka.com.br/precos) e [termos](https://bau.kafka.com.br/termos). |
| ISBNdb, Metabooks e feeds ONIX | Investigar segunda rodada se a amostra indicar ganho. Pedir amostra contratual de ISBNs e tipo de imagem, identificar os direitos e custos antes de integrar. Aceitar feed com frente e lombada separadas. [ISBNdb](https://isbndb.com/). |
| Catálogos institucionais e de varejo | Usar como referência para confirmar a edição, ou integrar quando houver API e acesso apropriado. WorldCat Search API exige acesso institucional. Acesso a uma página de produto por si só não entra como contrato de fonte para cache ou exportação. [OCLC](https://www.oclc.org/developer/api/oclc-apis/worldcat-search-api.en.html). |

**Arquivos e interfaces.** Criar `data/EditionArtworkResolver.kt`, `EditionArtworkResolverTest.kt` e adaptadores em `data/artwork/`. O contrato proposto é `suspend fun EditionArtworkProvider.find(isbn: String): List<EditionImage>`. Cada `EditionImage` identifica ISBN, face, fonte, URL, URL de atribuição e usos permitidos. O resolvedor recebe o livro, a face e a política de rede, e distingue *encontrada*, *sem resultado*, *temporariamente indisponível* e *precisa confirmar*. Conservar `loadArtwork` como ponto de entrada para as telas. Persistir a referência de origem por ISBN e face em tabela nova do Room, com migração de 6 para 7 testada. Separar a referência da cópia privada recortada e do cache transitório.

- [ ] Escrever testes para candidato correto, ISBN divergente, thumbnail genérico, erro 429, fonte fora do ar e foto do usuário mais recente que a resposta da consulta. Incluir restauração de backup 0.2.0, com URL Open Library válida ainda resolvível. Um registro de exportação nunca restaura um arquivo de foto ausente.
- [ ] Implementar a cadeia de candidatos. Ordem inicial para frente é foto e escolha explícita, ficha da editora, edição Open Library, correspondências exatas nas fontes habilitadas, fallback por ISBN. Se duas fontes confiáveis discordarem, apresentar as imagens e a origem para confirmação. Sem ISBN, permitir uma busca sugerida por título, autor, idioma, formato, editora e ano com confirmação explícita.
- [ ] Respeitar cotas, `Retry-After`, cache negativo de até 24h para ausência confirmada e retentativa para erro transitório. Deduplicar por ISBN, face e origem. Começar com dois carregamentos simultâneos por host ou menos quando o limite exigir. Validar HTTPS e hosts do adaptador, MIME de imagem, dimensões e tamanho antes de decodificar. Cache offline somente nas origens elegíveis. A estante renderiza o que já tem e a busca continua em paralelo.
- [ ] Adicionar **Completar imagens da estante** para consultar as capas e lombadas faltantes de todos os exemplares. Reaplicar a busca a cada novo cadastro e quando o leitor confirmar a edição de um livro antigo. Deduplicar consultas da mesma edição, preencher as faces elegíveis e manter seleção individual de fotos. Mostrar progresso, cancelar e retomar trabalho pendente após perda da rede ou fechamento do app. Usar uma revisão da imagem para preservar o recorte se a edição for alterada durante a busca.
- [ ] Conferir a amostra do A1 e a fila inteira do acervo. Registrar o ganho exclusivo de cada fonte e o total restante por motivo. Se um catálogo devolver imagens inconclusivas ou vazias, passar às demais fontes e oferecer a próxima ação para cada face pendente. Aceitar zero trocas silenciosas de edição, reprocessar o mesmo acervo sem duplicar exemplares e preservar todas as fotos confirmadas. Enviar `feat(capas): recupera imagens faltantes no acervo inteiro`.

## A3. Lombadas originais e captura prática

**Arquivos.** `data/BookPhotos.kt`, `ui/ArtworkScreen.kt`, `ui/ScanScreen.kt`, `ui/PhotoCrop.kt`, `ui/BookArt.kt`, `ui/BookRenderer.kt` e `EditionArtworkResolverTest.kt`.

- [ ] Testar que a foto lateral aprovada só muda a face `SPINE`. Verificar troca de edição, recorte após rotação e reabertura no modo avião. Verificar que uma galeria editorial com frente, contracapa e mockup não atribui a face `SPINE` à galeria inteira.
- [ ] Dar preferência a foto local ou a uma imagem editorial identificada como lombada. Aceitar face lateral isolada de uma foto editorial em perspectiva só após conferência e recorte de quatro cantos, com qualidade legível. A mesma tela aceita fotografar uma lombada direto do detalhe, sem precisar escanear ou editar os metadados. Reaproveitar o seletor, o OCR opcional e a aprovação de recorte.
- [ ] Na fila **Completar imagens da estante**, mostrar filtros **Sem capa**, **Sem lombada** e **Confirmar edição**. Permitir escolher fotos da galeria ou capturar as faces faltantes em sequência, com recorte, aprovação por exemplar, próximo livro e opção de pular. Se houver uma imagem externa duvidosa, comparar com a ficha do exemplar antes de escolher. Ausência de foto mantém a etiqueta neutra na estante e mostra páginas no Story em perspectiva. O detalhe indica **Lombada original**, **Minha foto** ou **Sem foto da lombada**, conforme a origem.
- [ ] Validar a mesma face offline na estante, no detalhe e no Story em dois ISBNs com a frente parecida. Exercitar uma fila com ambos os lados faltando, livros parcialmente resolvidos, rotação durante o recorte, pulo e retomada. Ao aprovar uma imagem, tirar apenas aquela face da fila e atualizar os contadores imediatamente. Registrar o número restante por face e por motivo. Enviar `feat(lombadas): mostra a face original e completa as pendências`.

## B1. Compor a estante mista

**Arquivos.** `domain/Shelf.kt`, novo `domain/ShelfLayout.kt`, `ui/ShelfScreen.kt`, `ui/BookArt.kt`, `ui/BookGeometry.kt` e `ShelfLayoutTest.kt`. Contrato proposto `layoutShelf(items: List<ShelfItem>, widthDp: Float, options: ShelfSettings): List<ShelfRow>`. Cada item informa largura, altura e face exibida. As medidas são resolvidas antes de carregar o bitmap final.

- [ ] Escrever testes com sete livros finos, dois grossos, capa muito larga, estante com um só livro, mudança de largura, fonte ampliada e foto carregando. Verificar ausência de sobreposição, base alinhada, ordem preservada e ausência de relayout quando a miniatura termina de carregar. Incluir 132 livros e filtro aplicado durante a reorganização.
- [ ] Atribuir frente ou lombada por volume no modo **Mista**. Usar três escolhas persistidas em cada volume, **Automático**, **Destacar capa**, **Exibir lombada**. O automático favorece a lombada original. Destaca leituras atuais e livros explicitamente escolhidos, com fallback para uma frente disponível quando faltarem lombadas. Manter a ordem atual dos livros. Uma fileira pode começar ou terminar com qualquer face e aceitar sequência de lombadas. Limitar destaques automáticos pelo espaço e não por coluna fixa.
- [ ] Calcular largura das lombadas pela proporção da foto, dimensões editoriais, estimativa pela paginação ou faixa neutra, nessa ordem. Usar ângulo próximo do frontal para lombadas entre vizinhos. Empacotar de esquerda para direita, com 0–3 dp de folga visual e última fileira alinhada à esquerda. Preservar alvos acionáveis. Quando a lombada ficar estreita para toque direto, abrir seletor acessível da fileira com os mesmos livros e opção permanente em **Lista**. Oferecer **Agrupar por leitura** preservando filtros e ordem de cada seção.
- [ ] Definir um único painel **Organizar estante** com vista, ordenação, agrupamento e acesso à personalização. Menu do exemplar permite escolher a face sem sair da estante. Confirmar referências visuais em 360, 412 e 600 dp, temas claro e escuro e TalkBack no aparelho. Enviar `feat(estante): encaixa frentes e lombadas por exemplar`.

## B2. Corrigir o widget no Android

**Arquivos.** `widget/ReaderWidget.kt`, `LibraryViewModel.kt`, `ui/ProfileScreen.kt`, `res/layout/widget_*.xml`, `res/xml*/widget_*.xml`, `WidgetTest.kt`.

- [ ] Reproduzir no launcher do usuário ou em One UI e no launcher de referência. Registrar versão do Android e launcher, ID/tamanho em dp, ajuste de privacidade, estado após instalar, reabrir, atualizar e redimensionar. Não anexar screenshot com dados pessoais. Se a configuração estiver ligada, validar que o estado privado é correto. Se estiver desligada, isolar falha de reenvio, restauração ou redimensionamento.
- [ ] Testar reaplicação de `RemoteViews` nas sequências conteúdo → privado → conteúdo, vazio → conteúdo e alteração de tamanho durante atualização. Assegurar que uma atualização antiga não volta a expor título, imagem, descrição ou atalho depois da privacidade. Testar ID novo e restaurado e ausência de cache.
- [ ] Implementar três estados visuais explícitos. Privado mostra ícone, “Conteúdo privado” e acesso a preferências. Vazio indica como adicionar o primeiro livro. Com conteúdo, mostrar miniaturas proporcionais ao tamanho, com menos itens quando a área é pequena. Definir tamanhos por widget e versões compatíveis com Android 8, incluindo preview apropriada. Preservar a configuração de privacidade já feita. A ação de revelar conteúdo passa pelo controle explícito no app. [Layouts responsivos](https://developer.android.com/develop/ui/views/appwidgets/layouts) e [prévias](https://developer.android.com/develop/ui/views/appwidgets/previews).
- [ ] Verificar as três variantes de widget no launcher, com rede e em modo avião. Atualizar o miniwidget ao preencher uma capa, sem depender de editar o título. Enviar `fix(widgets): restaura a miniestante ao mudar privacidade e tamanho`.

## C1. Fundos e objetos 3D

**Arquivos.** `domain/Shelf.kt`, novo `ui/ShelfSceneEditor.kt`, `ui/ShelfScreen.kt`, novo `ui/ShelfDecorRenderer.kt`, `data/Backup.kt` e catálogo em `app/src/main/assets/shelf/`.

| Cenário | Material de referência para curadoria |
| --- | --- |
| Reboco claro | Parede quente mineral, prateleira de carvalho e luz de janela suave. [Plaster 001](https://ambientcg.com/view?id=Plaster001). |
| Madeira escura | Textura de madeira em escala discreta, tom nogueira e luz superior que mantém a leitura das lombadas. [Wooden Planks](https://polyhaven.com/a/wooden_planks). |
| Linho natural | Trama suave, balanço neutro, sombra curta e contraste constante no cabeçalho. [Fabric 030](https://ambientcg.com/view?id=Fabric030). |
| Verde de estudo | Versão tonal do reboco, com verde profundo e prateleira de madeira. Esse cenário usa os mesmos materiais aprovados e outra iluminação. |

- [ ] Selecionar e adaptar os materiais de licença CC0, testar em 360 e 600 dp e guardar autoria, origem, licença, derivação e resolução. Gerar versões WebP para o APK. Propor orçamento inicial de até 2 MB para a galeria de fundos em conjunto, com dimensionamento de decode. Manter os três ambientes atuais no seletor e uma opção simples para contraste. [Licença ambientCG](https://docs.ambientcg.com/license/) e [licença Poly Haven](https://polyhaven.com/license).
- [ ] Criar um vaso de cerâmica com planta e um relógio de mesa como objetos com volume, proporção, luz e sombras compatíveis com o livro. Usar modelos próprios ou CC0. Renderizar poses em tamanho adequado com transparência offline. A posição e a escala são configuráveis na cena. Se for necessário interagir com rotação contínua dos objetos, avaliar um motor 3D depois da primeira entrega.
- [ ] Em **Personalizar**, trocar fundo e madeira com prévia, adicionar objeto, mover entre posições permitidas, girar entre ângulos e remover. Disponibilizar mover por botões acessíveis. Cada objeto consome a largura real de sua posição no mesmo empacotamento dos livros. Ao faltar espaço, mostrar a posição livre mais próxima ou permitir outra prateleira.
- [ ] Salvar ID do cenário, objetos e âncoras persistentes associados à seção ou ao livro vizinho. Um filtro temporário não troca a ordem salva. Assets removidos ou IDs de versão futura voltam ao ambiente estável. Validar restauração de preferências antigas, fundo offline e cancelamento de edição sem alterar a cena salva. Enviar `feat(estante): adiciona cenários e objetos personalizáveis`.

## C2. Menus, ícones e criação do plano

**Arquivos.** `ui/Theme.kt`, `ui/Components.kt`, `ui/ReaderNavigation.kt`, `ui/PlanEditor.kt`, `ui/PlanSummary.kt`, `ui/PlanScreen.kt`, `ui/TodayScreen.kt`, `res/drawable/ic_*.xml` e `docs/design-system.md`.

- [ ] Prototipar os estados principais com os tokens atuais. Refinar a escala de títulos, linhas divisórias, espaçamento e fundos em claro e escuro. Usar Lora para títulos de seção e Source Sans 3 para ações e leitura longa. Atualizar traço, terminais e tamanho óptico dos ícones de Hoje, Estante, Explorar, Perfil, câmera, filtro e edição. Manter os rótulos dos destinos e os controles do Android.
- [ ] Consolidar as opções da estante em **Organizar estante** e **Personalizar**. Preservar busca e adicionar livro no cabeçalho. No detalhe, priorizar retomar leitura, registrar e abrir o caderno. Mover correções e ações pouco frequentes para o menu identificado. Em Hoje, deixar visíveis a próxima ação e a meta. Em Perfil, organizar preferências por leitura, widgets, aparência e dados. Testar menus curtos, foco, rotação, fonte a 200%, teclado e áreas de 48 dp.
- [ ] Redesenhar a entrada de plano. Primeiro, objetivo e gêneros com escolhas visíveis. Segundo, rotina com dias, minutos, turno e lembrete opcional. Terceiro, histórico de 12 meses e primeiro livro opcional, pelo acervo, pesquisa ou câmera. Por fim, **Seu plano de leitura**, com edição por seção, total semanal, horário se escolhido, primeiro livro e previsão. Rascunho sobrevive durante a navegação e à rotação. Agenda local só muda ao confirmar. Para um plano já salvo, abrir a seção a editar diretamente.
- [ ] Fazer a tela de chegada lembrar a clareza do vídeo. Destacar a faixa de livros nos próximos 12 meses se houver calibração. Mostrar turno, frequência, minutos semanais, páginas por dia e data estimada do primeiro livro quando houver base. Durante a calibração usar **Previsão após a primeira sessão** e o atalho de registro. Diferenciar zero explícito, ausência de histórico e disponibilidade zero. Respeitar cronômetro em andamento, leitura em curso e cancelamento. Usar `Library.previewPlan` e os cálculos atuais.
- [ ] Testar cinco caminhos em Compose e Android real. Primeiro plano sem livro, edição da rotina, retorno da câmera sem perder rascunho, confirmação com cronômetro ativo e primeira sessão seguida de faixa calculada. Conferir estimativas contra os testes determinísticos atuais. Usar um conjunto de ícones consistente no modo escuro, no claro e com tecnologia assistiva. Enviar `feat(ui): refina a navegação e a criação do plano`.

## C3. Story com acabamento editorial

**Arquivos.** `ui/StoryRenderer.kt`, `ui/StoryScreen.kt`, `ui/StoryExport.kt`, `ui/BookRenderer.kt`, `res/values/story.xml` e `StoryTest.kt`.

- [ ] Prototipar o novo **Noturno** em 1080 × 1920. Dentro da área segura dos Stories, usar assinatura discreta no alto, luz suave em diagonal da direita, fundo verde com textura sutil, livro grande em três quartos e sombra de contato. A lombada entra apenas quando for original ou tiver sido fotografada. O reflexo pode ser uma camada suave sob o livro, restrita a poucos pixels perceptíveis. O livro ocupa aproximadamente 47–53% da altura nos títulos curtos. Começar com margem lateral de 96 px e manter marca, livro, título e nota entre y=250 e y=1650.
- [ ] Usar título em Lora com até três linhas, marca “Reading Max” no alto, autoria opcional com corpo menor e estrelas douradas com variação tonal suave. Manter o título do acervo, inclusive pontuação e idioma da edição. **Editorial** usa papel e luz do dia com a mesma hierarquia. Com capa ausente ou indisponível para exportar, usar composição tipográfica bem espaçada e ação **Adicionar foto** no editor.
- [ ] Organizar o editor em **Modelo**, **O que mostrar** e **Salvar ou compartilhar**. A abertura, o nome e a data começam desligados. A frase digitada para o Story tem campo próprio. Mudanças nos campos recalculam a composição. A prévia ampliada e o PNG exportado preservam exatamente os mesmos pixels. Respeitar a atribuição da arte, quando aplicável, e mostrar o resultado da política de exportação antes de salvar.
- [ ] Testar frente e lombada de referência, frente sem lombada, ausência de capa, título curto e longo, zero a cinco estrelas, frase vazia ou comprida, tamanho e margens. Comparar a prévia e o PNG pixel a pixel. Validar ambos os modelos no compositor do Instagram sem publicar. Enviar `feat(story): redesenha a imagem com luz e tipografia editorial`.

## D1. Verificar e preparar a entrega

- [ ] Fazer o upgrade do APK 0.2.0 para o próximo build com uma biblioteca de teste realista. Comparar IDs, fotos, histórico, sessões, planos, widgets, leiaute e backup. Rodar `testDebugUnitTest`, `lintDebug`, `assembleDebug` e `assembleDebugAndroidTest` em cópia limpa. Executar `connectedDebugAndroidTest` com o aparelho autorizado.
- [ ] Conferir os 24 casos da matriz e medir a cobertura do acervo inteiro quando estiver disponível para teste privado. Comparar os mesmos exemplares antes e depois, com números separados de frente, lombada e ambas. Registrar só resultados agregados e categorias de pendências na issue. Reproduzir a miniestante no launcher do aparelho. Medir rolagem, picos de alocação de bitmaps e tempo de preenchimento com 132 registros em modo avião e com rede. Usar a 0.2.0 no mesmo aparelho como referência.
- [ ] Conferir em TalkBack e fonte de 200% se filtros, seleção de livro, edição de plano, ajustes do widget e ações do Story continuam alcançáveis. Comparar claro e escuro em 360, 412 e 600 dp. Usar leitura assistiva também na seleção de posições dos objetos.
- [ ] Atualizar o guia e as capturas públicas com edições de domínio público ou autorizadas. Conferir assinatura e versão do APK de teste, registrar o SHA-256 e relacionar os resultados por fase. Enviar `docs(android): registra as verificações da versão 0.3.0`.

## Ordem e marcos

| Marco | Etapas | Entrega demonstrável |
| --- | --- | --- |
| 1 | A1 → A2 | Cobertura medida no acervo inteiro, busca recuperável para imagens faltantes e atribuição por edição em registros novos e antigos. |
| 2 | A3 → B1 | Fila para completar as faces físicas restantes, lombadas originais visíveis, livros encostados visualmente e frentes individuais em destaque. |
| 3 | B2 | Widget reproduzido e corrigido no launcher, incluindo estado privado. A investigação pode começar enquanto os primeiros marcos avançam. |
| 4 | C1 | Galeria de ambientes e prateleiras com vaso e relógio configuráveis. |
| 5 | C2 → C3 | Menus e plano redesenhados e exportação de Stories com o acabamento escolhido. |
| 6 | D1 | APK testado, guia de atualização e resultados dos aceites na issue. |

## Cenários críticos da revisão

- Trocar o recorte enquanto uma API retorna outro candidato. A2 e A3 conferem preservação da foto aprovada.
- Catálogo retorna arte genérica para o ISBN certo ou omite o formato. A1 e A2 verificam arte, face e edição.
- A estante carrega primeiro com imagens em cache e depois recebe fotos maiores. B1 assegura estabilidade da fileira.
- O launcher reaplica o widget depois de a privacidade mudar. B2 verifica que as imagens e atalhos acompanham a configuração vigente.
- O leitor edita o plano, abre a câmera e volta com cronômetro ativo. C2 testa preservação do rascunho e do cronômetro.
- Título longo, frase ligada e ausência de lombada mudam o enquadramento. C3 testa área segura e igualdade entre prévia e PNG.
