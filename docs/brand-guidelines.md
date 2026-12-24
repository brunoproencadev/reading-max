# Reading Max — identidade visual

## Essência

**Leia com intenção. Guarde o que importa.**

Reading Max é um companheiro de leitura. Ele combina o prazer de uma biblioteca pessoal com a clareza de um diário de leitura e a constância de um plano praticável. É acolhedor, curioso, sóbrio e organizado. Sua identidade é editorial, com superfícies que lembram papel, traços de madeira e vegetação, e uma linguagem precisa para métricas e ações.

### Direção criativa

**Biblioteca contemporânea.** Imagine uma coleção pessoal de livros, iluminada por luz natural. O verde profundo remete ao estudo e à concentração; o papel creme traz calor; o terracota marca pequenos momentos importantes. Em telas funcionais, a tipografia sem serifa, o espaço generoso e a hierarquia objetiva mantêm as informações fáceis de entender.

| Sentimento | Expressão visual |
|---|---|
| Curiosidade | Capas visíveis, recomendações contextualizadas e detalhes editoriais |
| Tranquilidade | Papel, tons naturais, contraste legível e ritmo visual calmo |
| Constância | Progresso simples, metas ajustáveis e pequenas celebrações |
| Identidade | Estantes personalizáveis e avaliações com apresentação refinada |

## Marca

O símbolo é um livro aberto estilizado, cujas duas páginas se abrem para cima, com um pequeno marcador colorido. O desenho funciona em tamanhos reduzidos e remete ao ato de retornar a uma leitura. O logotipo combina o símbolo com o nome **Reading Max** em tipografia serifada de caráter editorial.

- Versão principal: símbolo e nome em verde profundo sobre papel.
- Versão inversa: símbolo e nome em papel sobre verde profundo.
- Ícone Android: campo verde profundo, duas páginas em papel e marcador terracota. Preparar foreground/background de ícone adaptativo na implementação e testar recorte circular e arredondado.
- Área de proteção: pelo menos a metade da altura do símbolo ao redor da assinatura. Ícone pequeno utiliza o símbolo sozinho. Marca completa recomendada a partir de 120 dp de largura; símbolo a partir de 24 dp.
- Conservar proporção e contraste; usar a versão monocromática em contextos restritos. O marcador é detalhe visual secundário e pode desaparecer no menor tamanho.

A [galeria](../design/index.html#marca) apresenta a assinatura e seu ícone, junto das aplicações propostas. O [ícone em PNG 512×512](../design/app-icon.png) é a proposta visual de aplicativo. O conceito é original e pode ser refinado na validação visual com o criador.

## Paleta de marca

| Nome | Hex | Função |
|---|---|---|
| Verde tinta | `#283B31` | Marca, texto, superfícies de destaque |
| Verde folha | `#315D47` | Ação principal e progresso |
| Papel | `#F7F2E9` | Fundo de tela |
| Marfim | `#FFFCF6` | Superfícies e fundos de informação |
| Terra | `#A34B35` | Detalhes, marcador e ênfase editorial |
| Dourado | `#91631F` | Avaliações e calor visual |
| Madeira | `#76523A` | Prateleiras e detalhes do espaço de biblioteca |

O tema escuro utiliza um verde quase preto e papel claro, com folha mais luminosa para ações. A paleta de capas reais permanece fiel às imagens das obras. Todos os elementos interativos usam papéis semânticos definidos nos [tokens](../design/tokens.json).

## Tipografia

- **Lora** (400, 500, 600 e itálico) para títulos grandes, marca, citações e composição editorial.
- **Source Sans 3** (400, 500, 600, 700) para texto, navegação, rótulos, dados e ações. Números tabulares em cronômetro e estatísticas.
- Carregar versões locais das fontes sob licença compatível na implementação. Fallback na galeria: Georgia e fonte do sistema. O Android deve respeitar a escala de fonte do usuário.

## Voz

| Princípio | Exemplo |
|---|---|
| Próxima ação concreta | “Continue sua leitura” |
| Metas flexíveis | “Que tal reservar 15 minutos hoje?” |
| Celebração sóbria | “Mais um livro na sua história.” |
| Estimativa transparente | “Cerca de 11 livros no seu ritmo atual.” |
| Confirmação honesta | “Encontramos duas edições. Qual é a sua?” |
| Memória ativa | “O que você lembra deste capítulo?” |

O aplicativo se comunica em português brasileiro, com tratamento direto por “você”. Mensagens curtas, verbos de ação, feedback específico e ausência de pressão por sequências perdidas. Evitar termos técnicos em funções de leitura. Usar “estante”, “sessão”, “plano de leitura” e “revisão” consistentemente.

## Fotografia e materiais

Capas são o principal elemento visual e seguem proporções reais. Exibir cores e texturas naturais em prateleiras cuidadosamente trabalhadas, evitando competir com as obras. A experiência de estante permite temas Papel e nogueira, Carvalho claro e Biblioteca noturna, com fundos decorativos opcionais. Nas demais telas, predominam superfícies lisas e tipografia; materiais têm finalidade estética localizada. Imagens de livros e lombadas devem possuir fonte registrada; o usuário poderá fornecer a própria fotografia.

## Aplicações

- App icon, tela inicial, cabeçalho, widget, tela de início de sessão.
- Biblioteca virtual com estante visual e lista equivalente.
- Cards de Story em formato vertical, com assinatura, capa, título e avaliação personalizável.
- Perfil e estantes públicas, mantendo a fotografia e a personalização do leitor como protagonistas.
