# Reading Max

<img align="right" src="docs/preview/icone.png" alt="Ícone do Reading Max, livro aberto com marcador terracota" width="92">

**Leia com intenção. Guarde o que importa.**

Aplicativo pessoal para Android que combina estante virtual, plano de leitura e revisão de ideias. A versão 0.1.0 funciona sem conta e guarda o acervo no aparelho. Interface em português brasileiro para Android 8 ou superior.

[Instalação e uso](docs/android.md) · [Andamento](tasks/todo.md) · [Visão do produto](docs/product.md)

| Hoje | Carvalho claro | Biblioteca noturna |
| --- | --- | --- |
| <img src="docs/preview/hoje.png" width="265" alt="Meta de hoje e leitura atual"> | <img src="docs/preview/carvalho.png" width="265" alt="Estante com capas apoiadas nas prateleiras de carvalho"> | <img src="docs/preview/noturna.png" width="265" alt="Estante de lombadas no ambiente noturno"> |

As capturas são renderizações da interface Android com dados de teste. O app começa com a estante vazia.

## O que já funciona

- **Hoje** mostra a meta, o livro em andamento e a previsão de término quando houver dados. Use o cronômetro ou registre a sessão manualmente. Compare e confirme ajustes de rotina quando ficar tempo em aberto.
- **Estante** reúne capas, lombadas e lista acessível, com três ambientes e ordenação manual. Cadastre manualmente ou pesquise por título, autor ou ISBN. A câmera e a galeria permitem procurar o código de barras ou o texto de uma capa ou lombada. Confira a edição antes de salvar.
- **Explorar** prioriza livros do acervo e sugere novas leituras com motivos baseados em gêneros, objetivo, avaliações e disponibilidade.
- **Caderno** guarda notas, trechos e resumos. Transforme uma ideia em cartão e responda de memória antes de revelar a resposta. O próximo intervalo depende de como foi lembrar.
- **Perfil** separa o tempo de leitura e de escuta, exibe o histórico e permite configurar o painel, os lembretes, a privacidade dos widgets e o backup em JSON.
- **Stories** gera um PNG vertical com capa, estrelas e campos opcionais. Escolha um dos dois modelos e confira a prévia antes de salvar ou compartilhar.

| Papel e nogueira | Revisão | Prévia de Story |
| --- | --- | --- |
| <img src="docs/preview/lombadas.png" width="265" alt="Lombadas no ambiente de papel e nogueira"> | <img src="docs/preview/revisao.png" width="265" alt="Cartão de revisão com resposta oculta"> | <img src="docs/preview/story-previa.png" width="265" alt="Editor e prévia do Story com opções de privacidade"> |

[Ver um Story exportado em 1080 × 1920](docs/preview/story.png) · [Ver os widgets](docs/android.md#widgets)

## Compilar

Com JDK 17 e Android SDK 35 configurado, execute na raiz do projeto.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

O APK local fica em `app/build/outputs/apk/debug/app-debug.apk`. O [guia Android](docs/android.md) explica a instalação, as permissões, as estimativas e as verificações em aparelho. Esta versão é de teste pessoal. Não há publicação na Play Store.

## Escopo e referências

As buscas e capas de catálogo usam serviços externos. O planejamento, o registro de sessões e a revisão de cartões funcionam localmente. A leitura de várias lombadas em uma única foto, a sincronização entre contas, os perfis públicos e o assistente generativo fazem parte do [plano de construção](tasks/plan.md).

| Referência | Conteúdo |
| --- | --- |
| [Visão do produto](docs/product.md) | Jornadas, requisitos e critérios de sucesso |
| [Backlog](tasks/todo.md) | Implementação e verificações pendentes por fase |
| [Identidade visual](docs/brand-guidelines.md) | Marca, cores, tipografia e voz |
| [Design system](docs/design-system.md) | Componentes, padrões de navegação e acessibilidade |
| [Tokens](design/tokens.json) | Valores de referência usados na interface |
| [Galeria inicial](design/index.html) | Estudo visual anterior ao app, com [ícone](design/app-icon.png) e [Story](design/story-example.png) de referência |
