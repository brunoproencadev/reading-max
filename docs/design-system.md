# Reading Max — design system e padrões

Base Android Material 3, personalizada pela [identidade visual](brand-guidelines.md). A [galeria visual](../design/index.html) demonstra as decisões e o [JSON de tokens](../design/tokens.json) é a referência implementável. Telas da galeria são conceitos com dados ilustrativos.

## Fundamentos

| Fundamento | Decisão |
|---|---|
| Grade | 4 dp; margens 20 dp em celulares compactos e 24 dp em telas maiores; espaçamento padrão 8/12/16/24/32 dp |
| Tipografia | Lora para títulos, Source Sans 3 para UI; `sp` responsivo às configurações do sistema |
| Forma | Campos e chips 12 dp; cartões 16 dp; folhas modais 24 dp; botões com raio 12 dp |
| Elevação | Tonalidade e borda fina; elevação discreta para modais, prateleiras e livro físico |
| Iconografia | Material Symbols Outlined/Rounded, 24 dp; rótulo textual para ações principais |
| Movimento | 150–250 ms em seleção, expansão e transições; até 350 ms em celebração breve; respeitar redução de movimento |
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

O conjunto possui níveis de cores primitivas, funções semânticas claras/escuras e aliases de componentes. Mapear `primary`, `onPrimary`, `surface`, `onSurface`, `surfaceVariant`, `outline` e `error` no `ColorScheme` do Material 3; `background`, `accent`, `rating`, `shelf` e `progressTrack` são extensões da marca. O MaterialTheme controla a paleta, tipografia e formas. A estante oferece tema próprio dentro da tela. Os widgets reutilizam valores de tema sem reutilizar composables Compose incompatíveis com Glance. [Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3) · [Glance](https://developer.android.com/develop/ui/compose/glance)

Tema por padrão acompanha sistema, com escolha claro/escuro persistida. Evitar sobreposição dinâmica de cores na primeira identidade do produto. Testar contrastes entre fundos e textos em ambos os temas; bordas decorativas suaves não são a única indicação de foco ou estado.

## Navegação

Quatro destinos persistentes em barra inferior no celular. Em telas largas, adaptar para NavigationRail e layout de detalhe quando couber.

| Destino | Conteúdo |
|---|---|
| Hoje | Dia atual, próxima ação, progresso, revisões e cartão de plano |
| Estante | Estante gráfica/lista, busca, filtros, detalhes e cadastro |
| Explorar | Recomendações, pesquisa de novos livros e estantes/leitores públicos |
| Perfil | Histórico, estatísticas, metas, preferências, conta e identidade pública |

O acesso a Planejamento é explícito em Hoje e Perfil. Revisões são acessadas por Hoje e pela leitura correspondente. A ação primária contextual inicia sessão em Hoje, cadastra livro em Estante e abre recomendação em Explorar. O assistente aparece no detalhe de leitura e nas revisões. Antes de uma fase futura estar pronta, esconder destinos sem função ou apresentar conteúdo já entregue; preservar navegação coerente.

```mermaid
flowchart LR
  Inicio[Hoje] --> Plano[Plano de leitura]
  Inicio --> Sessao[Sessão]
  Inicio --> Revisao[Revisão]
  Estante --> Detalhe[Detalhe do livro]
  Estante --> Cadastro[Adicionar livro / scanner]
  Detalhe --> Sessao
  Detalhe --> Notas[Notas e assistente]
  Sessao --> Concluir[Conclusão e avaliação]
  Concluir --> Stories[Prévia para Stories]
  Explorar --> Detalhe
  Explorar --> Publico[Perfil público]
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
| `BookCover` | 2:3 como fallback, aspecto da capa real preservado, raio 4 dp | Loading, capa ausente tipográfica, falha, descrição título/autor |
| `ReadingCard` | Capa 72×108 dp, título/autor, progresso, ação principal | Sem plano, em leitura, pausada, concluída; por unidade |
| `ProgressBar` | 6–8 dp, folha, trilha semântica, valor numérico junto | 0–100%, indeterminado, meta cumprida; semântica percentual |
| `GoalSummary` | Métrica atual/target, unidade, faixa e origem da previsão quando aplicável | Ausência, progresso, meta completa, ajuste sugerido |
| `ShelfRow` | Prateleira proporcional e lombadas com alturas/larguras relativas, suporte capas | Vazia, carregando, selecionada, edição; equivalente em lista e reordenar por ações |
| `RatingStars` | Cinco estrelas de 24 dp visuais, cada alvo 48 dp; nota 1–5 opcional | Sem nota, selecionada, leitura apenas; anunciar “4 de 5 estrelas” |
| `ReviewCard` | Pergunta, revelar resposta, depois opções de lembrança | Oculta, revelada, acerto/erro, revisão vencida; ordem de foco |
| `MetricTile` | Número tabular, unidade e contexto temporal | Valor zero, sem dados, valor real; tendência com texto |
| `Notice` | Ícone, título curto, explicação, uma ação | Informação, sucesso, aviso, erro; anúncio quando relevante |
| `ModalSheet` | Canto 24 dp, título, rolagem, ações | Fechar com voltar, foco inicial e restauração ao fechar |
| `EmptyState` | Mensagem e única próxima ação | Ex.: “Sua estante começa aqui” / “Adicionar livro” |
| `SyncIndicator` | Ícone+texto localizado no Perfil e em falhas | Local, sincronizando, sincronizado, conflito, sem rede |

## Padrões de tela

A [proposta visual da próxima etapa](../tasks/visual-edicao-e-story.md) detalha o exemplar tridimensional, a confirmação de edição, o resumo do plano e a composição do Story. Os padrões abaixo registram a direção inicial.

### 1. Onboarding

Quatro passos curtos com indicador de progresso, voltar e continuar. Objetivos e gêneros, rotina semanal e turno, formatos, histórico dos últimos 12 meses e primeiro livro. Permitir pular dados opcionais e revisar depois. Ao finalizar, exibir plano de partida, premissas e botão “Usar este plano”. Solicitar permissões de câmera e notificação quando o usuário iniciar essas funções.

### 2. Hoje / plano

Cabeçalho com saudação e data local. Cartão de meta diário (minutos lidos/planejados). Um livro em destaque com progresso, tempo restante aproximado e “Iniciar leitura”. Próximas revisões e agenda semanal. O painel permite reordenar/ocultar cartões opcionais; restabelecer layout padrão. Mostrar sugestão de reajuste como aviso contextual, com proposta em folha comparando plano atual e novo, seguida de confirmação explícita.

### 3. Estante e detalhe

Cabeçalho com contagem, pesquisa, filtros e alternância estante/lista. Prateleiras por status ou coleções escolhidas. Capas e lombadas se apoiam visualmente sobre as prateleiras; a largura não determina a área de toque, que deve ser suficiente. Nas estantes densas, tocar na área abre seleção ampliada, com lista equivalente para TalkBack e acesso a mover para cima/baixo. Temas ilustram madeira, papel e luz; garantir contraste do cabeçalho sobre fundos. No detalhe, capa, título, autor, metadados da edição, status, progresso, ação contextual, sessões, notas, avaliação e revisões.

### 4. Cadastro e scanner

Oferecer busca, ISBN, foto de capa/lombada, foto de prateleira e manual; mostrar apenas métodos entregues. Câmera com moldura de enquadramento, luz, alternância e instruções. Resultados exibem capa/título/autor/editora/ano/ISBN quando disponíveis, evidência de correspondência e candidatos. Lote é uma fila: recorte -> candidato -> corrigir -> confirmar. Permitir guardar rascunho sem rede. Erro de foco, iluminação ou acesso ao catálogo oferece repetir e cadastro manual.

### 5. Sessão

Tela tranquila com tempo grande, nome do livro, posição inicial, pausa/retomada e finalizar. Fonte tabular, possibilidade de anotar sem perder o timer. Finalização abre folha com posição final ou delta de páginas/minutos de áudio, duração editável e nota opcional. Persistência protege a sessão interrompida. Confirmação exibe resumo; posição final oferece concluir livro. Excluir sessão pede confirmação e informa que estatísticas serão atualizadas.

### 6. Retenção

Lista com vencimento e obra, cartão com pergunta, botão “Revelar resposta”, depois “Esqueci”, “Difícil”, “Lembrei”. Exibir referência ao trecho ao revelar. Por gênero, adequar o tipo de exercício. Assistente demonstra fontes usadas e limite de progresso, permite editar material antes de enviar. Falha de IA mantém notas e cartões locais acessíveis.

### 7. Estatísticas

Períodos semanal, mensal, anual e histórico. Minutos ativos, livros concluídos, obras únicas e categorias de formato. Gráficos simples de barras ou linha com rótulos e resumo textual acessível. Exibir série de minutos de áudio separada da leitura de texto quando relevante. Previsão anual mostra faixa, premissas e link para editar rotina. Dados ausentes convidam a registrar sessão, nunca preenchem métricas fictícias.

### 8. Avaliação e Story

Ao concluir, registrar estrelas e comentário opcional. Prévia do card 9:16, com alternância dos campos (nota, título, nome público, data, frase própria, capa). Templates “Editorial” e “Noturno”. Marca pequena no rodapé. Renderização 1080×1920 px, margem lateral ≥96 px, conteúdo essencial entre y=250 e y=1650 para reduzir sobreposição com elementos da rede social. Adaptar títulos longos e texto a até três linhas ou usar variante de layout. Escolher “Salvar imagem” ou “Compartilhar” pelo Android, com fallback de salvar. Compartilhamento é voluntário e depende dos apps instalados. [Exemplo de exportação editorial](../design/story-example.png).

### 9. Widgets Android

2×2 progresso diário com minutos e livro, 4×2 livro atual com capa e atalho, 4×4 miniestante com tiles de livros. Tocar abre a tela correspondente por deep link. Atualizar quando sessão, meta ou livros mudarem. Configuração de widget permite ocultar título na tela inicial. Lembrete de turno e revisão respeita horário, permissão e preferências; desativável. Implementar com Glance e verificar launchers e redimensionamento reais.

### 10. Perfil e descoberta

Nome, avatar opcional, metas e histórico pessoal, exportação e preferências. Perfil público opcional com prévia do que será publicado, estantes selecionadas e avaliações escolhidas. Busca em Explorar utiliza perfis publicados. Mudança de visibilidade reflete nos dados de descoberta. Mensagens de estados vazios e erro são acionáveis.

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

Validar 360, 412 e 600 dp, modo claro/escuro, fonte ampliada, navegação por TalkBack, ordem de foco, orientação e estados. Cada componente implementado precisa usar tokens da marca, textos localizáveis, semântica e estado desabilitado/falha quando aplicável. A galeria é referência visual; a implementação usa controles e acessibilidade nativos. [Acessibilidade Android](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
