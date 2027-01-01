# Reading Max no Android

O pacote de teste é `br.com.readingmax` 0.2.0 para Android 8.0 ou superior. O acervo começa vazio e fica no aparelho. As [capturas do guia](preview/credits.md) usam dados de teste.

## Executar

Use JDK 17, Android SDK Platform 35 e Build Tools 34.0.0. Abra a raiz no Android Studio e indique o SDK local ou defina `sdk.dir` em `local.properties`. O Gradle Wrapper e o catálogo de versões estão no repositório. A primeira execução requer internet para resolver as dependências.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

**Antes de atualizar a 0.1.0**, finalize a sessão em andamento e exporte uma cópia pelo **Perfil**. O JSON exclui as fotos. Guarde os originais à parte. Mantenha o aplicativo instalado durante a atualização para preservar a base local.

Para instalar pelo Android Studio, escolha um dispositivo autorizado e execute o módulo `app`. Também é possível copiar o arquivo `app/build/outputs/apk/debug/app-debug.apk` para o celular ou usar o ADB no terminal da raiz.

```powershell
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:connectedDebugAndroidTest
```

Em macOS ou Linux, use `./gradlew` no lugar de `.\gradlew.bat`. Execute os testes instrumentados em um emulador ou aparelho de teste. O APK recebe a chave de depuração do computador. Se houver conflito de assinatura, interrompa a atualização e use uma compilação assinada com a chave original. Desinstalar o app apaga a biblioteca local.

### Catálogo conectado

Este teste opcional consulta quatro ISBNs públicos com o cliente do aplicativo, compara duas edições de *O Hobbit*, limpa o cache de memória e pede as miniaturas com a rede bloqueada para o carregador de imagens. Requer acesso aos serviços do catálogo e de capas durante a primeira leitura. O conjunto normal de testes funciona sem essas consultas.

```powershell
.\gradlew.bat -PliveCatalog=true :app:testDebugUnitTest --tests "*LiveCatalogTest*" --rerun
```

Os exemplos de Story de 1080 × 1920 ficam em `app/build/preview/live/`, com o ISBN no nome. Use-os para conferir a composição no ambiente local. As cinco estrelas são dados de demonstração. Os arquivos ficam fora do Git e não são publicados pelo teste.

## Primeira leitura

1. Na abertura, toque em **Montar meu plano**. Escolha objetivo, gêneros e formatos. Em **Quando você lê?**, marque os dias, informe os minutos e escolha o turno. **Ajustar cada dia** permite variar o tempo. Zero reserva um dia de descanso.
2. Informe quantos livros concluiu nos últimos 12 meses. Deixe em branco se não souber. Zero é um valor válido.
3. Em **Confira seu plano**, revise a rotina e, se quiser, escolha um livro da estante ou pesquise outro. A escolha só muda a leitura para **Lendo** ao confirmar. Um livro adicionado à estante continua cadastrado mesmo que você cancele a edição do plano.
4. Toque em **Usar este plano**. Quando aparecer **Registrar primeira sessão**, esse atalho também salva o plano e abre o registro. Cancelar o registro mantém a rotina e deixa o tempo de leitura inalterado.
5. Em **Hoje**, inicie o cronômetro ou registre uma sessão manual. Use páginas para o impresso, percentual para o livro digital e minutos de conteúdo para o áudio. O tempo de escuta pode ser diferente da posição no audiolivro.
6. **Meu plano** mostra os próximos sete dias. Havendo tempo em aberto, simule um ajuste antes de confirmar. É possível editar a rotina e definir uma prioridade entre leituras ativas. O cronômetro em andamento tem precedência.
7. No livro, abra **Caderno**. Salve uma ideia, um trecho ou um resumo e toque em **Transformar em pergunta**. Você pode editar o cartão sem alterar o texto original. Tente responder antes de revelar a resposta. A próxima revisão depende da sua avaliação.

| Dias e horários | Resumo de outro plano antes de confirmar |
| --- | --- |
| <img width="260" src="preview/rotina.png" alt="Seis dias de meia hora com domingo livre"> | <img width="260" src="preview/resumo.png" alt="Cinco manhãs de vinte minutos e primeiro livro opcional"> |

## Identificar uma edição

Em **Estante → +**, busque um título, autoria ou ISBN. Para usar a câmera ou a galeria, toque em **Escanear livro**. Enquadre o código de barras, uma capa ou uma única lombada em boa luz. O reconhecimento de texto e de EAN-13 ocorre no celular. Escolha o texto que vai para a busca. Uma lombada pode identificar a obra sem distinguir suas edições.

Em **Confira a edição**, compare ISBN, editora, ano e capa. Complete a paginação se estiver ausente. Use **Escolher outra edição** em caso de dúvida ou **Adicionar à estante** para confirmar. O título e a autoria já vêm preenchidos. Os créditos de tradução e ilustração dependem da fonte. Nomes com função incerta podem aparecer em **Outros créditos**.

O formulário com título e autoria serve para o cadastro manual e para corrigir erros do catálogo. No detalhe do livro, acesse **⋯ → Corrigir dados da edição**. Ao trocar a edição, confira a extensão e o progresso. A troca desvincula as fotos anteriores e mantém o histórico.

### Capa e lombada

A prioridade é a sua foto da frente, seguida da capa cadastrada para aquele ISBN pela editora, da imagem da edição na Open Library e da busca por ISBN exato. Há uma ficha verificada da [HarperCollins Brasil para o ISBN 9786555114744](https://harpercollins.com.br/products/as-cronicas-de-narnia-colecao-de-luxo-o-leao-a-feiticeira-e-o-guarda-roupa-cs-lewis). A disponibilidade e a correspondência de outras capas dependem do catálogo. O detalhe indica a origem. Se uma imagem antiga puder pertencer a outra impressão, confira em **Capa e lombada** antes de aceitá-la.

1. Abra **Adicionar capa** ou **Capa e lombada**. Escolha a frente ou a lombada. Para reaproveitar uma imagem do reconhecimento, ative **Aproveitar a foto no cadastro**.
2. Fotografe de frente ou escolha uma foto. Para a lombada, enquadre as duas extremidades na vertical. Gire e arraste os cantos até as bordas. **Ajuste fino** permite corrigir cada borda.
3. Toque em **Conferir recorte** e depois em **Usar esta foto**. As duas faces são independentes. Trocar ou remover uma foto preserva as sessões, a avaliação e a posição.

O app grava o recorte aprovado em JPEG privado, com até 2.048 pixels no lado maior, sem os metadados do original. Durante o cadastro, o recorte aprovado pode ficar temporariamente no cache privado para retomada. Se o Android limpar esse rascunho, descarte-o e escolha outra imagem. Guarde uma cópia dos originais fora do app.

### Ver na estante

Escolha **Capas**, **Mista**, **Lombadas** ou **Lista**. Em **Estante → Filtros**, escolha o ambiente e a ordenação. **Minha ordem → Organizar livros** permite mover itens pelas setas sem deslocar títulos ocultos pelo filtro.

A projeção usa ângulos definidos. Toque no livro em destaque para alternar entre **Ver capa de frente** e **Ver em 3D**. Sem foto da lombada, a vista em destaque mostra o bloco de páginas. Na fileira de lombadas, uma etiqueta identifica o título. Sem capa confirmada, uma ficha neutra ocupa o lugar da arte na estante.

## Criar um Story

Ao concluir, atribua de uma a cinco estrelas e escreva uma avaliação se desejar. Abra **Criar Story**, escolha **Noturno** ou **Editorial** e toque na prévia para ampliá-la. O mesmo desenho alimenta a prévia e o PNG de 1080 × 1920.

- **Frase de abertura** começa desligada. Ative para incluir “Uma leitura para guardar”. Ao desligar, o livro ocupa o espaço liberado.
- Nome e data também começam ocultos. O comentário da avaliação e as anotações ficam privados. **Frase para compartilhar** aceita um texto escrito só para essa imagem.
- Sem capa confirmada, use o título e a nota ou adicione uma foto. Mantenha pelo menos a capa ou o título visível.
- Use **Salvar imagem** para escolher o destino ou **Compartilhar** para abrir o seletor do Android. Confira o enquadramento no destino antes de publicar.

[Ver exemplo do PNG exportado](preview/story.png) · [Origem das imagens de teste](preview/credits.md)

## O que é calculado

- A meta de tempo soma as sessões do dia. O ritmo usa o avanço positivo dividido pela duração das sessões comparáveis daquela leitura nos últimos 30 dias. Corrigir uma posição para trás preserva o tempo e exclui esse avanço do ritmo.
- Uma duração completa exige sessões encadeadas do início ao fim. Até dispor de leituras completas, o app estima a duração a partir da extensão e do ritmo das leituras em andamento. A previsão anual combina a disponibilidade nos próximos 365 dias, o tempo por livro e o cumprimento recente do plano. O histórico informado começa com peso de até 40%, que diminui ao longo dos primeiros 90 dias. Ao completar um ano, o histórico de referência vem das conclusões registradas no app. A faixa representa cenários de duração e de cumprimento da rotina. Por exemplo, avançar 10 páginas em 20 minutos sugere cerca de 15 páginas em um dia de 30 minutos.
- As sugestões comparam favoritos, gêneros, objetivo, formatos, tempo e fila de leitura com uma seleção editorial local. A revisão usa intervalos de 1, 3, 7, 14 e 30 dias, ajustados por resposta. Essas funções dispensam serviços de IA generativa.
- O cronômetro usa o tempo monotônico do aparelho. O app salva parciais quando sai de primeiro plano e a cada minuto enquanto está aberto. No mesmo ciclo de inicialização, a sessão continua mesmo com o processo encerrado. Se o celular reiniciar, confira o intervalo posterior à última parcial antes de salvar.

## Dados e permissões

- O Room mantém livros, leituras, sessões, preferências, notas e cartões. Os esquemas em `app/schemas` acompanham as migrações automáticas. Não há conta, sincronização, perfil público ou envio de notas a serviços de IA.
- A busca envia o texto ou o ISBN confirmado à [Open Library](https://openlibrary.org/dev/docs/api/search). A [BrasilAPI](https://brasilapi.com.br/docs#tag/ISBN) serve como alternativa por ISBN. O app guarda até 20 resultados em memória por 10 minutos. As imagens externas vêm da [Open Library](https://openlibrary.org/dev/docs/api/covers) ou da ficha da editora. O cache pode ser limpo. Uma foto salva por você fica disponível offline.
- O app usa a câmera e o seletor de fotos do Android. Os modelos do ML Kit embarcados fazem o reconhecimento local. A imagem do exemplar fica no aparelho.
- O backup manual é JSON em texto simples. Guarde-o em local privado. O limite é 8 MiB e inclui histórico, anotações, avaliações, cartões e preferências do acervo. Ficam fora o cronômetro em andamento, as imagens e as configurações deste aparelho para widgets e avisos. Para incluir a sessão, finalize-a antes de exportar. A importação exige que o cronômetro esteja fechado.
- Na primeira abertura ou com estante vazia, a importação recupera também o plano e as preferências. Em acervo já preenchido, mantém o plano local e mescla registros compatíveis. Conflitos cancelam toda a importação. Não há sobrescrita automática.
- Os lembretes começam desativados. Ao ativar, o horário inicial é 8h, 14h ou 20h conforme o turno. Ele pode ser ajustado. O app pede a [permissão de notificação](https://developer.android.com/develop/ui/views/notifications/notification-permission) quando aplicável e usa um [alarme aproximado do Android](https://developer.android.com/develop/background-work/services/alarms). O sistema pode atrasar a entrega. Não há serviço contínuo.

## Widgets

| Meta do dia | Livro atual | Miniestante |
| --- | --- | --- |
| <img width="155" src="preview/widget-meta.png" alt="Tempo lido sobre a meta"> | <img width="310" src="preview/widget-livro.png" alt="Capa e progresso do livro"> | <img width="310" src="preview/widget-estante.png" alt="Seis livros da estante"> |

Use o seletor de widgets da tela inicial para adicionar a meta, o livro atual ou a miniestante. O toque leva ao painel de hoje, ao livro ou à estante. **Perfil → Preferências** permite ocultar os títulos e as capas. Ao reaplicar o modo privado, o widget limpa as imagens, descrições e atalhos individuais anteriores. As imagens acima foram renderizadas em teste com os layouts reais. As células e o espaço disponível variam com o launcher.

## Escolhas da versão pessoal

| Área | Implementação |
| --- | --- |
| Interface | Kotlin, Jetpack Compose, Material 3, quatro destinos e recursos em português. As fontes Lora e Source Sans 3 acompanham o APK. |
| Dados | Room v6, migrações automáticas, transações e validação ao importar. Preferências de avisos e privacidade dos widgets ficam no dispositivo. |
| Catálogo | Open Library por título, autor ou ISBN. BrasilAPI como alternativa por ISBN. Nenhuma chave externa é necessária. |
| Câmera | Captura de uma foto pelo Android, ou escolha de uma imagem. Leitura de EAN-13 e reconhecimento de texto em quatro rotações. O leitor escolhe o texto enviado e confirma a edição. |
| Tela inicial | Três widgets em `RemoteViews`. Atualização ao mudar os dados e pelo ciclo do launcher. |
| Exemplar | Projeção de frente, lombada e páginas em Canvas. Fotos locais têm prioridade. A espessura usa o número de páginas quando disponível. |
| Story | O mesmo desenho em Canvas alimenta a prévia, o arquivo e o compartilhamento com acesso de leitura pelo `FileProvider`. |

O [plano inicial](../tasks/plan.md) descreve a arquitetura de longo prazo. Usar os seletores do sistema e `RemoteViews` nesta etapa reduz as dependências de câmera e widgets. A configuração de lint está fixada em 8.8.2 para compatibilidade com os analisadores de Lifecycle. O pacote e a assinatura definitivos de distribuição ainda estão em aberto.

## Verificação da versão 0.2.0

A compilação local de 31 de dezembro de 2026 gerou o APK de depuração e o pacote de testes instrumentados. O APK principal traz código de versão 2, o mesmo identificador e o mesmo certificado de depuração da compilação local 0.1.0. Passou na verificação de assinatura v2 e no alinhamento de 4 bytes. As digitalizações em `src/test` ficam fora do pacote de instalação.

| Verificação | Resultado local |
| --- | --- |
| Testes e lint | 97 testes locais aprovados, nenhum ignorado. Lint sem erros ou avisos. Relatório em `app/build/reports/lint-results-debug.html`. |
| Dados | Migrações de bancos antigos para Room 6, importação do JSON anterior, troca de fotos, restauração de rascunho aprovado e tratamento de cache ausente. |
| Imagens | Estante com 132 registros, múltiplas fotos em alta resolução, alternância de vistas, miniaturas privadas dos widgets e PNG exportado comparado pixel a pixel. |
| Catálogo com rede | Quatro capas carregadas e quatro miniaturas recuperadas do cache em disco com rede bloqueada no carregador. Os dois ISBNs de *O Hobbit* retornaram capas distintas e 336 e 320 páginas. O ISBN de *Dom Casmurro* trouxe imagem sem paginação. |

O teste conectado usa uma amostra pequena, com um registro da editora e três da Open Library. Ele não mede a taxa de acerto da câmera nem garante que outras edições tenham capa. A [issue #1](https://github.com/brunoproencadev/reading-max/issues/1) registra as revisões, a reprodução em pasta limpa e as verificações que ainda dependem de dispositivo.

## Validação no aparelho

Os testes locais em Robolectric cobrem o fluxo de leitura e a interface em ambientes simulados de Android 8 e 15, incluindo larguras de 360, 412 e 600 dp e fonte a 200% em tela pequena. As capturas são produzidas em `app/build/preview/`. As etapas abaixo continuam pendentes em dispositivo. Preserve as fotos do acervo e as capturas com dados pessoais fora das issues.

| Verificação | Resultado esperado no aparelho |
| --- | --- |
| Atualização | Com uma biblioteca de teste na 0.1.0, instalar a 0.2.0 mantendo os dados. Conferir livros, notas, progresso, créditos e confirmação das capas antigas. |
| `connectedDebugAndroidTest` | Reconhecer um EAN-13 sem texto e uma lombada sintética vertical. Abrir o PNG exportado pelo provedor e rejeitar o compartilhamento da base, dos recortes privados e dos rascunhos. |
| Primeira leitura em modo avião | Cadastrar, ler, pausar, fechar o processo, reabrir, concluir e avaliar. Conferir se existe apenas uma sessão. |
| Reinício do celular | Iniciar o cronômetro, usar o app por um minuto, reiniciar e verificar a duração recuperada. Confirmar ou corrigir o valor antes de salvar. |
| Câmera e catálogo | Fotografar 30 exemplares em condições variadas. Registrar por exemplar se o título correspondeu, se o ISBN coincidiu com a edição e quando foi necessária correção. Verificar também a ausência de rede. |
| Fidelidade e fluidez | Escolher duas edições da mesma obra e um livro sem imagem. Fotografar frente e lombada separadamente. Girar o aparelho durante o recorte, abrir offline, alternar vistas e rolar a estante. Comparar o resultado com cada exemplar. |
| Plano | Criar a rotina, escolher o primeiro livro, salvar e registrar progresso. Conferir a previsão antes e depois do registro. |
| Widgets e lembretes | Redimensionar os três widgets, abrir seus atalhos, testar a opção de privacidade e observar a atualização após uma sessão. Permitir, negar e desligar o aviso diário. |
| Compartilhamento | Salvar os dois modelos. Conferir visualmente a margem do título, a nota e os campos ocultos. Alternar a frase de abertura. Conferir o PNG e abrir os dois modelos no compositor do Instagram sem publicar. |
| Backup | Exportar uma cópia, restaurar em outro dispositivo e comparar os dados. Testar conflito sem perder o conteúdo atual. |
| Acessibilidade | Usar TalkBack nas quatro vistas da estante, na avaliação e no cronômetro. Conferir foco, rotação, teclado e contraste em luz natural. |
