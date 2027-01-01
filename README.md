# Reading Max

<img align="right" src="docs/preview/icone.png" alt="Ícone do Reading Max, livro aberto com marcador terracota" width="92">

**Leia com intenção. Guarde o que importa.**

Aplicativo pessoal para Android que combina estante virtual, plano de leitura e revisão de ideias. A versão 0.2.0 funciona sem conta e guarda o acervo no aparelho. Interface em português brasileiro para Android 8 ou superior.

[Instalação e uso](docs/android.md) · [Andamento no GitHub #1](https://github.com/brunoproencadev/reading-max/issues/1) · [Visão do produto](docs/product.md)

| Hoje | Carvalho claro | Biblioteca noturna |
| --- | --- | --- |
| <img src="docs/preview/hoje.png" width="265" alt="Meta de hoje e leitura atual"> | <img src="docs/preview/carvalho.png" width="265" alt="Estante com capas apoiadas nas prateleiras de carvalho"> | <img src="docs/preview/noturna.png" width="265" alt="As mesmas edições na estante escura"> |

As telas mostram a interface Android com [capas de acervos públicos e dados de teste](docs/preview/credits.md). Sua estante começa vazia.

## Do exemplar físico ao Story

1. **Confira a edição.** Pesquise por título, autoria ou ISBN. Você também pode fotografar o código de barras, a capa ou uma lombada. O reconhecimento acontece no celular. Escolha a edição comparando ISBN, editora e ano. Os dados encontrados já vêm preenchidos.
2. **Veja o livro em perspectiva.** A projeção 3D preserva a arte da capa. Se faltar uma imagem ou se a impressão for diferente, abra **Capa e lombada** e recorte suas próprias fotos. Sem foto da lombada, o exemplar em destaque mostra as páginas. Toque no controle de vista frontal para conferir a arte de frente.
3. **Compartilhe sua leitura.** Escolha Noturno ou Editorial e amplie a prévia. “Uma leitura para guardar” começa desligada. Seu comentário de avaliação fica privado. Você pode escrever uma frase só para o Story.

| Estante mista | Detalhe do exemplar | Prévia do Story |
| --- | --- | --- |
| <img src="docs/preview/mista.png" width="265" alt="Capas e lombadas lado a lado"> | <img src="docs/preview/livro.png" width="265" alt="Capa de Paulicea Desvairada em perspectiva e com o bloco de páginas visível"> | <img src="docs/preview/story-previa.png" width="265" alt="Prévia do Story com estrelas e sem frase de abertura"> |

[Ver o PNG exportado em 1080 × 1920](docs/preview/story.png) · [Conferir o detalhe no tema escuro](docs/preview/livro-noturno.png) · [Ver os widgets](docs/android.md#widgets)

## Acompanhe a leitura

- **Meu plano** combina sua rotina, os livros concluídos nos últimos 12 meses e o ritmo das sessões. Confira os dias de descanso e o total semanal antes de salvar. A previsão em faixa aparece quando houver dados suficientes para estimar a duração de uma leitura.
- **Hoje** mostra a meta, o livro em andamento e a previsão de término quando houver dados. Use o cronômetro ou registre a sessão manualmente. Compare e confirme ajustes de rotina quando ficar tempo em aberto.
- **Estante** alterna entre capas, vista mista, lombadas e lista acessível. Escolha um dos três ambientes, filtre o acervo e organize os livros na sua ordem.
- **Explorar** prioriza livros do acervo e sugere novas leituras com motivos baseados em gêneros, objetivo, avaliações e disponibilidade.
- **Caderno** guarda notas, trechos e resumos. Transforme uma ideia em cartão e responda de memória antes de revelar a resposta. O próximo intervalo depende de como foi lembrar.
- **Perfil** separa o tempo de leitura e de escuta, exibe o histórico e permite configurar o painel, os lembretes, a privacidade dos widgets e o backup em JSON.

| Rotina | Papel e nogueira | Revisão |
| --- | --- | --- |
| <img src="docs/preview/rotina.png" width="265" alt="Escolha de minutos e dias de leitura"> | <img src="docs/preview/lombadas.png" width="265" alt="Lombadas no ambiente de papel e nogueira"> | <img src="docs/preview/revisao.png" width="265" alt="Cartão de revisão com resposta oculta"> |

## Compilar

Com JDK 17 e Android SDK 35 configurado, execute na raiz do projeto.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

O APK local fica em `app/build/outputs/apk/debug/app-debug.apk`. O [guia Android](docs/android.md) explica a instalação, as permissões, as estimativas e as verificações em aparelho. Antes de atualizar uma instalação existente, exporte o JSON e guarde as fotos à parte. O backup exclui as imagens. Esta versão é de teste pessoal. Não há publicação na Play Store.

## Escopo e referências

As buscas e capas de catálogo usam serviços externos. O planejamento, o registro de sessões e a revisão de cartões funcionam localmente. A leitura de várias lombadas em uma única foto, a sincronização entre contas, os perfis públicos e o assistente generativo fazem parte do [plano de construção](tasks/plan.md).

| Referência | Conteúdo |
| --- | --- |
| [Visão do produto](docs/product.md) | Jornadas, requisitos e critérios de sucesso |
| [Edições e Story](tasks/visual-edicao-e-story.md) | Critérios da experiência visual da versão 0.2.0 |
| [Backlog](tasks/todo.md) | Implementação e verificações pendentes por fase |
| [Identidade visual](docs/brand-guidelines.md) | Marca, cores, tipografia e voz |
| [Design system](docs/design-system.md) | Componentes, padrões de navegação e acessibilidade |
| [Tokens](design/tokens.json) | Valores de referência usados na interface |
| [Galeria inicial](design/index.html) | Estudo visual anterior ao app, com [ícone](design/app-icon.png) e [Story](design/story-example.png) de referência |
