# Reading Max — design system e padrões

Base Android Material 3, personalizada pela [identidade visual](brand-guidelines.md). Consulte as [telas do Android](../README.md), o [guia de uso](android.md) e os [tokens](../design/tokens.json). A [galeria conceitual](../design/index.html) registra o primeiro estudo visual.

## Fundamentos

| Fundamento | Decisão |
|---|---|
| Grade | 4 dp; margens 20 dp em celulares compactos e 24 dp em telas maiores; espaçamento padrão 8/12/16/24/32 dp |
| Tipografia | Lora para títulos, Source Sans 3 para UI; `sp` responsivo às configurações do sistema |
| Forma | Campos e chips 12 dp; cartões 16 dp; folhas modais 24 dp; botões com raio 12 dp |
| Elevação | Tonalidade e borda fina; elevação discreta para modais, prateleiras e livro físico |
| Iconografia | Vetores XML de 24 dp, traço arredondado e nomes acessíveis. Usar rótulos nas ações principais. |
| Movimento | Transições de 150–250 ms e mudança da vista do livro em 290 ms. Respeitar redução de movimento. |
| Acessibilidade | Alvos 48×48 dp, contraste mínimo 4,5:1 para texto comum e 3:1 para grandes elementos, sem depender da cor, TalkBack e escala até 200% |

### Tipos de texto

| Token | Fonte | Peso | Tamanho / entrelinha |
|---|---|---|---|
| display | Lora | 500 | 36 / 44 sp |
| headline | Lora | 500 | 28 / 36 sp |
| title | Lora | 600 | 20 / 28 sp |
| bodyLarge | Source Sans 3 | 400 | 16 / 24 sp |
| body | Source Sans 3 | 400 | 14 / 20 sp |
| label | Source Sans 3 | 600 | 14 / 20 sp |
| caption | Source Sans 3 | 500 | 12 / 16 sp |
| metric | Source Sans 3 | 600 | 32 / 40 sp |

### Aplicação de tokens

O [tema Compose](../app/src/main/java/br/com/readingmax/ui/Theme.kt) mapeia as cores semânticas, a tipografia e as formas para o [Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3). Os ambientes da estante têm iluminação própria. Os widgets aplicam a identidade visual nos layouts XML.

Tema por padrão acompanha sistema, com escolha claro/escuro persistida. Evitar sobreposição dinâmica de cores na primeira identidade do produto. Testar contrastes entre fundos e textos em ambos os temas; bordas decorativas suaves não são a única indicação de foco ou estado.

## Navegação

Quatro destinos na barra inferior. Detalhes, confirmação, leitura e revisão usam a navegação de retorno do Android.

| Destino | Conteúdo |
|---|---|
| Hoje | Dia atual, próxima ação, progresso, revisões e cartão de plano |
| Estante | Estante gráfica/lista, busca, filtros, detalhes e cadastro |
| Explorar | Sugestões do acervo, recomendações locais e pesquisa de livros |
| Perfil | Histórico, estatísticas, metas, preferências e backup |

O acesso a Planejamento é explícito em Hoje e Perfil. Revisões são acessadas por Hoje e pela leitura correspondente. A ação primária contextual inicia sessão em Hoje, cadastra livro em Estante e abre recomendação em Explorar. O assistente aparece no detalhe de leitura e nas revisões. Antes de uma fase futura estar pronta, esconder destinos sem função ou apresentar conteúdo já entregue; preservar navegação coerente.

```mermaid
flowchart LR
  Inicio[Hoje] --> Plano[Plano de leitura]
  Inicio --> Sessao[Sessão]
  Inicio --> Revisao[Revisão]
  Estante --> Detalhe[Detalhe do livro]
  Estante --> Cadastro[Adicionar livro / scanner]
  Detalhe --> Sessao
  Detalhe --> Notas[Notas e cartões]
  Sessao --> Concluir[Conclusão e avaliação]
  Concluir --> Stories[Prévia para Stories]
  Explorar --> Detalhe
  Explorar --> Cadastro
  Perfil --> Plano
  Perfil --> Dados[Estatísticas e configurações]
```

## Biblioteca de componentes

| Componente | Comportamento / dimensão | Estados e acessibilidade |
|---|---|---|
| `PrimaryButton` | Preenchido folha/onPrimary, 48 dp, raio 12, label e ícone opcional | Normal, pressionado, foco, loading com texto, disabled |
| `SecondaryButton` | Borda contrastante, 48 dp, ação alternativa | Foco visível, disabled; texto explicita ação |
| `TextField` | 56 dp mínimo, label persistente, helper e mensagem | Normal, focus, erro textual, disabled; teclado adequado |
| `StatusChip` / `FilterChip` | 32 dp visual mínimo, área de toque 48 dp, ícone/check de seleção | Quero ler, lendo, pausado, concluído, abandonado; semântica de seleção |
| `BookCover` | Área 2:3 com ajuste da imagem inteira e proporção da edição preservada | Reservar espaço ao carregar, informar a origem e usar etiqueta neutra se faltar arte |
| `InspectBook` | Exemplar grande com mudança de ângulo ao toque | Nome da ação atual e acesso à vista frontal |
| `ReadingCard` | Capa 72×108 dp, título/autor, progresso, ação principal | Sem plano, em leitura, pausada, concluída; por unidade |
| `ProgressBar` | 6–8 dp, folha, trilha semântica, valor numérico junto | 0–100%, indeterminado, meta cumprida; semântica percentual |
| `GoalSummary` | Métrica atual/target, unidade, faixa e origem da previsão quando aplicável | Ausência, progresso, meta completa, ajuste sugerido |
| `ShelfBook` | Frente ou lombada projetada sobre a prateleira com sombra de contato | Informar título, autoria, estado da leitura e origem da capa. Alternativa em lista |
| `RoutineOverview` | Ícone de turno, resumo semanal e sete marcadores de dias | Nome dos dias, minutos e folgas em texto para a tecnologia assistiva |
| `RatingStars` | Cinco estrelas de 24 dp visuais, cada alvo 48 dp; nota 1–5 opcional | Sem nota, selecionada, leitura apenas; anunciar “4 de 5 estrelas” |
| `ReviewCard` | Pergunta, revelar resposta, depois opções de lembrança | Oculta, revelada, acerto/erro, revisão vencida; ordem de foco |
| `MetricTile` | Número tabular, unidade e contexto temporal | Valor zero, sem dados, valor real; tendência com texto |
| `Notice` | Ícone, título curto, explicação, uma ação | Informação, sucesso, aviso, erro; anúncio quando relevante |
| `ModalSheet` | Canto 24 dp, título, rolagem, ações | Fechar com voltar, foco inicial e restauração ao fechar |
| `EmptyState` | Mensagem e única próxima ação | Ex.: “Sua estante começa aqui” / “Adicionar livro” |
| `StoryScreen` | Prévia 9:16 ampliável e opções próximas à imagem | Indicar campos visíveis, falta de capa e resultado ao salvar ou compartilhar |

## Padrões de tela

Estes padrões orientam a versão pessoal 0.2.0. A [especificação visual](../tasks/visual-edicao-e-story.md) reúne os critérios de fidelidade. A [galeria do aplicativo](../README.md) usa a interface Android e imagens de teste.

### 1. Primeiro plano

Apresentar cinco etapas com indicador, retorno e continuidade após rotação. A abertura pede o nome opcional. Em seguida vêm objetivo, gêneros e formatos na mesma tela, rotina e turno na seguinte, histórico dos últimos 12 meses e, por último, resumo. Distinguir zero livros de histórico desconhecido. O leitor pode escolher o primeiro livro ou seguir sem ele.

Em **Quando você lê?**, manter os sete dias com alvos de pelo menos 48 dp. Quebrar a fileira quando a largura ou a escala de fonte exigir. **Ajustar cada dia** abre minutos individuais. Atualizar o total semanal durante a edição. O resumo combina ícone e nome do turno, minutos, dias ativos e folgas. A seleção do livro só altera a leitura ativa na confirmação.

### 2. Hoje e Meu plano

Mostrar data local, tempo lido e planejado, próximo livro e ações de leitura. A miniatura preserva a arte confirmada. O painel permite priorizar o livro ou a meta. A agenda exibe os próximos sete dias. Para compensar tempo em aberto, comparar os planos antes de confirmar.

Separar o histórico da projeção dos próximos 12 meses. Apresentar uma faixa e a origem da estimativa. Enquanto faltar ritmo ou extensão, indicar o próximo dado útil. O atalho **Registrar primeira sessão** informa quando também salva o plano. Respeitar o cronômetro ativo.

### 3. Estante e detalhe

A contagem, a busca, os filtros e a inclusão ficam acima das prateleiras. Manter as quatro vistas identificadas por nome. Em **Capas**, predomina a frente. Em **Mista**, alternar frentes e lombadas. Em **Lombadas**, usar a foto lateral quando disponível ou uma etiqueta legível. **Lista** oferece busca, seleção e setas para organização manual. Preservar área de toque mesmo nas lombadas estreitas.

Usar o mesmo modelo de livro na estante, na confirmação, no detalhe e no Story. A perspectiva projeta a textura inteira da capa. A lombada usa sua própria foto. Na ausência dela, mostrar o lado das páginas no exemplar em destaque. Ajustar a espessura conforme o número de páginas disponível. Manter sombra de contato e luz suave nas bordas, com o centro da arte livre. O toque alterna entre perspectiva e vista frontal em 290 ms. A vista frontal permite conferir a arte da edição.

### 4. Cadastro e fotografia

Oferecer busca, ISBN, câmera, galeria e cadastro manual. Uma foto por vez. Após a leitura local, permitir escolher o texto e revisá-lo antes de consultar o catálogo. Em **Confira a edição**, exibir o exemplar, autoria, créditos identificados e dados disponíveis. Identificar duplicatas, oferecer outra edição e pedir a paginação apenas quando necessária. **Adicionar à estante** confirma o livro. A correção de dados importados fica no menu do detalhe.

Explicitar a origem da capa e a falta de imagem confirmada. Usar **Capa e lombada** para recortes independentes, com rotação, ajuste fino das bordas, prévia e aprovação. A foto da busca só entra no cadastro por escolha do leitor. Se o cache expirar, explicar como escolher outra foto ou continuar sem ela.

### 5. Sessão

Mostrar livro, tempo e posição, com ações de pausa, retomada e finalização. Usar números tabulares. A posição corresponde a páginas, percentual ou minutos de conteúdo. Preservar os registros anteriores ao corrigir a posição. Ao finalizar, perguntar se o livro foi concluído quando aplicável.

### 6. Retenção

Usar o texto salvo no caderno como referência para criar uma pergunta editável. Durante a revisão, mostrar primeiro a pergunta, depois **Ver resposta** e as opções de lembrança. A resposta fica oculta até a ação do leitor. Preservar o texto original ao editar o cartão.

### 7. Estatísticas

Distinguir minutos de leitura e escuta. Associar cada métrica a um período, com valores numéricos e unidades visíveis. Separar conclusões e obras únicas. Em caso de falta de dados, orientar o registro de uma sessão.

### 8. Avaliação e Story

Estrelas e comentário pertencem à avaliação. Para publicar uma frase, usar um campo independente. Na primeira abertura, selecionar Noturno, com fundo verde profundo e luz suave atrás do exemplar. Oferecer Editorial em papel claro. Posicionar livro, título, autoria, estrelas e assinatura nessa ordem. “Uma leitura para guardar”, nome e data começam ocultos. Recalcular a posição do livro quando a abertura mudar. Sem capa confirmada, centralizar a composição tipográfica e oferecer a inclusão da foto.

A prévia ampliável e o arquivo salvo usam a mesma composição em 1080 × 1920 px. Manter margem lateral mínima de 96 px e conteúdo essencial entre y=250 e y=1650. Acomodar títulos em até três linhas, com redução gradual e reticências no limite. Permitir salvar o PNG ou escolher um destino pelo Android. [Exemplo de exportação](preview/story.png).

### 9. Widgets Android

Três layouts em `RemoteViews` reutilizam as cores e a tipografia da marca. Meta de hoje abre Hoje. Leitura atual abre o livro. Minha estante reúne até seis exemplares em duas fileiras. Usar fotos locais ou capas disponíveis em cache. Ao mudar a privacidade ou esvaziar uma posição, limpar também a imagem, o texto acessível e os atalhos anteriores. Conferir tamanhos no launcher do aparelho.

### 10. Perfil e descoberta

Perfil reúne histórico pessoal, configurações, preferências de leitura e backup. Explorar prioriza escolhas da estante e explica as sugestões. Conta, sincronização, assistente generativo e descoberta de leitores fazem parte da [visão futura](product.md).

## Estados transversais

| Estado | Padrão |
|---|---|
| Carregando | Skeleton com mesmas proporções ou progresso indeterminado; preservar dados locais durante atualização |
| Vazio | Ícone decorativo opcional e próxima ação; distinguir zero real de dados ausentes |
| Offline | Mostrar informação disponível; busca remota falha com opção manual, revisão local funciona |
| Falha | Texto específico, repetir quando adequado, preservar entrada e rascunhos |
| Sucesso | Feedback breve de gravação, progresso ou conclusão; undo quando seguro |
| Conflito | Explicar versões encontradas, mostrar diferenças e oferecer resolução explícita |
| Permissão negada | Explicar utilidade, alternativa manual e acesso às configurações quando necessário |

## Critérios de implementação visual

Validar 360, 412 e 600 dp, modo claro/escuro, fonte ampliada, navegação por TalkBack, ordem de foco, orientação e estados. Cada componente implementado precisa usar tokens da marca, textos localizáveis, semântica e estado desabilitado/falha quando aplicável. O [roteiro de validação](android.md#validação-no-aparelho) distingue verificações locais e em aparelho. [Acessibilidade Android](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
