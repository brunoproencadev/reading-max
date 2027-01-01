# Reading Max — edição física, estante e Story

Especificação da versão pessoal 0.2.0. A capa da edição é o elemento principal da estante, da confirmação de cadastro e do Story. O resumo do plano mostra o que cabe na rotina e quais dados sustentam a previsão. Consulte o [guia Android](../docs/android.md) e a [issue #1](https://github.com/brunoproencadev/reading-max/issues/1) para acompanhar a implementação e os testes.

## O que aproveitar das referências

| Referência | Decisão para o Reading Max |
| --- | --- |
| Vídeo, abertura | Apresentar a estante com frentes e lombadas de proporções variadas, iluminação suave e sombra de contato nas prateleiras. |
| Vídeo, cerca de 1:14 | Mostrar o livro reconhecido em perspectiva, com título, autoria e dados da edição. A ação principal confirma o exemplar. |
| Vídeo, últimos segundos | Colocar turno, dias, minutos e previsão em um resumo fácil de conferir. Exibir a faixa calculada e explicitar a confiança. |
| Story publicado de Nárnia | Livro central em três quartos, capa da edição em destaque, fundo escuro com luz suave, título e estrelas abaixo. O texto com fundo preto foi adicionado no Instagram. |
| Story atual do Reading Max | Manter os modelos Noturno e Editorial. Deixar “Uma leitura para guardar” como opção desligada inicialmente e recolher o espaço quando estiver oculta. |

Usar a paleta verde, papel e madeira do Reading Max. As referências orientam a composição e a hierarquia. O vídeo e as imagens de referência ficam fora do repositório.

## Capa e lombada da edição

1. **Origem.** Exibir primeiro a foto da capa escolhida pelo leitor. Na falta dela, usar a capa vinculada à edição selecionada. Começar pelo registro de edição e, se faltar imagem, buscar pelo ISBN exato. Comparar título, idioma, editora e ano na confirmação, especialmente quando houver versões parecidas. Exibir a origem no detalhe. [Open Library Covers API](https://openlibrary.org/dev/docs/api/covers)
2. **Ajuste pelo exemplar.** Em “Capa e lombada”, permitir fotografar ou escolher uma imagem, girar, recortar pelas bordas do livro e aprovar o resultado. Capa e lombada são fotos independentes. A foto usada no OCR só vira textura quando o leitor escolher guardá-la. Salvar a cópia recortada em armazenamento privado, com tamanho limitado e sem dados de localização. [Seletor de fotos do Android](https://developer.android.com/training/data-storage/shared/photo-picker)
3. **Quando faltar imagem.** Usar lateral neutra ou virar o livro para mostrar o bloco de páginas quando faltar foto da lombada. Sem capa confiável, usar uma miniatura neutra com a ação “Adicionar capa” no detalhe. No Story, permitir seguir com título e nota ou adicionar a imagem antes de exportar.
4. **Continuidade.** Reaproveitar URLs associadas a edições já selecionadas quando a origem puder ser confirmada. Capas antigas de origem ambígua ficam pendentes de conferência. Adicionar ou trocar uma foto mantém o mesmo livro, posição, sessões, notas e avaliações. Se mudar de edição, revisar extensão e compatibilidade do progresso antes de aplicar. Guardar as fotos selecionadas para uso offline e validar restauração do JSON antigo. Nesta etapa, o JSON continua sem imagens e o exportador explicita isso.

## Visual tridimensional

Usar um único modelo de livro com frente, lombada e bloco de páginas, projetado com perspectiva no Canvas do Android. A capa e a lombada fornecidas entram como texturas nas faces correspondentes. Preservar a proporção e as cores da arte. Usar espessura estimada pelas páginas, quando disponíveis, e iluminação suave para dar volume. A primeira entrega usa ângulos definidos. Um modelo inspecionável em 360° exigiria imagens adicionais.

| Superfície | Comportamento |
| --- | --- |
| Estante | Livros apoiados na prateleira, com ângulos discretos e texturas conforme a visualização. A lista e os nomes acessíveis continuam disponíveis. |
| Confirmação e detalhe | Livro maior em três quartos. Ao tocar, pode-se ver a capa de frente para conferir o exemplar. |
| Hoje, listas e widgets | Miniaturas da mesma capa, em tamanhos adequados a cada tela. Widgets usam a cópia local ou o cache existente. |
| Story | Livro como elemento dominante. O ângulo mostra frente e lombada se houver foto, ou frente e páginas. O mesmo renderizador alimenta prévia e PNG. |

## Cadastro e confirmação

Na versão 0.1.0, o mesmo formulário atendia ao cadastro manual e às correções de dados importados. Ao escolher uma edição pronta, a tela parecia exigir o preenchimento de tudo. A versão 0.2.0 separa a confirmação da correção e trata os créditos conforme as informações fornecidas pelo catálogo.

- **Edição encontrada.** Abrir “Confira a edição” com capa, título, autoria, editora, ano e ISBN disponíveis. Ação principal “Adicionar à estante”. Se houver dúvida, mostrar “Escolher outra edição”. Permitir completar a paginação ali mesmo quando ela faltar.
- **Dados do catálogo.** Título e autoria aparecem como informação. “Corrigir dados da edição” fica no menu do detalhe e abre o formulário quando necessário. Separar autor, tradução e ilustração se a fonte informar os papéis. Quando os papéis forem desconhecidos, preservar os nomes recebidos em vez de adivinhar atribuições.
- **Cadastro manual.** Manter título e autoria editáveis para livros sem registro útil. No detalhe, oferecer “Capa e lombada” como ação independente. Trocar a imagem deve ser possível sem reabrir todo o cadastro.

## Montagem e apresentação do plano

Concentrar a configuração em histórico, preferências e rotina. Mostrar os dias e minutos juntos, com o total semanal atualizado enquanto o leitor edita. Usar o turno escolhido como contexto do plano. O primeiro livro pode ser selecionado pela estante, pelo ISBN ou pela foto e aparece no resumo assim que a edição for confirmada. O leitor também pode seguir sem escolher um livro.

O resumo apresenta **dias de leitura e de descanso, turno, minutos por dia e por semana, próximo livro e previsão**. Usar os cálculos do aplicativo. Mostrar páginas por dia e faixa anual quando houver base de tempo e avanço. Enquanto faltar essa base, indicar o dado necessário e oferecer “Registrar primeira sessão”. Exibir o histórico informado separadamente da faixa futura. Evitar um número anual exato ou uma curva de crescimento quando o app ainda está calibrando. Revisar a previsão conforme as sessões são registradas.

## Story de leitura concluída

O modelo Noturno passa a abrir com fundo verde profundo, luz difusa atrás do exemplar, sombra sob o livro, título da edição abaixo e estrelas na cor do tema. A assinatura Reading Max é discreta. Manter uma versão clara no Editorial. Usar margens de segurança para a interface do Instagram e acomodar títulos longos em até três linhas com redução moderada de tamanho.

Em “O que mostrar”, adicionar **Frase de abertura** para “Uma leitura para guardar”. A opção inicia desligada e o layout recalcula a posição do livro e dos textos quando ela muda. A frase pessoal segue disponível em seu controle atual. Nome, data, capa, título e nota continuam com os controles próprios. Nenhum comentário da avaliação é inserido automaticamente. PNG vertical de **1080 × 1920**, com a mesma composição da prévia.

## Validação para fechar a etapa

- Conferir três exemplares lado a lado com a mídia física, incluindo duas edições da mesma obra e um livro sem capa no catálogo. Usar Nárnia e O Hobbit das referências se os exemplares e as imagens estiverem disponíveis. A frente e a lombada precisam corresponder à edição confirmada ou à foto aprovada.
- Verificar a estante e o detalhe em claro e escuro, com capas largas e estreitas, lista acessível, rolagem de acervo grande e uso offline. Conferir se fotos e histórico sobrevivem ao encerramento do app.
- Passar pela busca de um livro encontrado, cadastro manual, correção de metadados, troca de foto e tentativa de selecionar um ISBN já cadastrado. Verificar acervo e progresso após migração de uma biblioteca 0.1.0.
- Comparar os dois modelos de Story com a frase ligada e desligada, livros com título longo e ausência de capa. Abrir a imagem no compositor do Instagram em um Android, sem publicar.
- Percorrer a montagem do plano com histórico zero e desconhecido, dias de descanso, ausência de calibração e ritmo medido. Conferir que a previsão exibida corresponde às sessões e à disponibilidade.

O [backlog](todo.md#edições-físicas-e-experiência-visual) organiza as entregas e a ordem dos commits.
