# Reading Max no Android

O pacote de teste é `br.com.readingmax` 0.1.0 para Android 8.0 ou superior. A biblioteca fica no aparelho e pode começar vazia. As capturas deste repositório usam dados de teste.

## Executar

Use JDK 17, Android SDK Platform 35 e Build Tools 34.0.0. Abra a raiz no Android Studio e indique o SDK local ou defina `sdk.dir` em `local.properties`. O Gradle Wrapper e o catálogo de versões estão no repositório. A primeira execução requer internet para resolver as dependências.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

Para instalar pelo Android Studio, escolha um dispositivo autorizado e execute o módulo `app`. Também é possível copiar o arquivo `app/build/outputs/apk/debug/app-debug.apk` para o celular ou usar o ADB no terminal da raiz.

```powershell
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:connectedDebugAndroidTest
```

Em macOS ou Linux, use `./gradlew` no lugar de `.\gradlew.bat`. O teste instrumentado precisa de um emulador ou aparelho. O APK de depuração recebe a chave de debug do computador. Antes de trocar de máquina, assinatura ou desinstalar, exporte a biblioteca. Uma nova assinatura pode impedir a atualização direta.

### Catálogo conectado

Este teste opcional consulta quatro ISBNs públicos com o cliente do aplicativo, compara duas edições de *O Hobbit*, limpa o cache de memória e pede as miniaturas com a rede bloqueada para o carregador de imagens. Requer acesso aos serviços do catálogo e de capas durante a primeira leitura. O conjunto normal de testes funciona sem essas consultas.

```powershell
.\gradlew.bat -PliveCatalog=true :app:testDebugUnitTest --tests "*LiveCatalogTest*" --rerun
```

Os exemplos de Story de 1080 × 1920 ficam em `app/build/preview/live/`, com o ISBN no nome. Use-os para conferir a composição no ambiente local. As cinco estrelas são dados de demonstração. Os arquivos ficam fora do Git e não são publicados pelo teste.

## Primeira leitura

1. **Montar meu plano** registra interesses, formatos, tempo por dia e turno. Use zero nos dias livres. Histórico em branco significa desconhecido. Zero livros é um dado válido.
2. Em **Estante → +**, cadastre um livro ou busque título, autor ou ISBN. Uma foto de capa ou lombada pode sugerir texto. Confira o ISBN, o ano e a editora antes de salvar. Selecione **Lendo** para iniciar.
3. Em **Hoje**, inicie o cronômetro ou registre uma sessão manual. Use páginas para o impresso, percentual para livro digital e minutos de conteúdo para áudio. O tempo de escuta pode ser diferente da posição no audiolivro.
4. **Meu plano** mostra os próximos sete dias. Havendo tempo em aberto, simule o ajuste e só depois confirme. É possível editar a rotina e escolher uma prioridade quando há mais de uma leitura ativa.
5. No livro, abra **Caderno**. Salve uma ideia, um trecho ou um resumo e toque em **Transformar em pergunta**. Você pode editar o cartão sem alterar o texto original. Tente responder antes de revelar a resposta. O app calcula a próxima revisão conforme a sua avaliação.
6. Ao concluir, dê uma nota de 1 a 5 e escreva uma avaliação se desejar. Confira os campos públicos na prévia e salve ou compartilhe o PNG de 1080 × 1920. O compartilhamento passa pelo seletor do Android. A publicação é sua.
7. Em **Estante → Filtros**, escolha o ambiente e a ordenação. **Minha ordem → Organizar livros** permite mover os itens pelas setas. Busca e filtros só mostram os títulos correspondentes. Mover os livros preserva os lugares dos demais.
8. Adicione os widgets de meta, livro atual ou miniestante pelo seletor de widgets da tela inicial. Em **Perfil → Preferências**, oculte títulos e capas ou ative o lembrete diário, se desejar.

## O que é calculado

- A meta de tempo soma as sessões do dia. O ritmo usa o avanço positivo dividido pela duração das sessões comparáveis daquela leitura nos últimos 30 dias. Corrigir uma posição para trás preserva o tempo e exclui esse avanço do ritmo.
- Uma duração completa exige sessões encadeadas do início ao fim. A previsão anual combina a disponibilidade nos próximos 365 dias, o tempo por livro e o cumprimento recente do plano. O histórico informado começa com peso de até 40%, que diminui ao longo dos primeiros 90 dias. Ao completar um ano, o histórico de referência vem das conclusões registradas no app. Antes da primeira estimativa, informe a extensão e registre ao menos uma sessão com tempo e avanço.
- As sugestões comparam favoritos, gêneros, objetivo, formatos, tempo e fila de leitura com uma seleção editorial local. A revisão usa intervalos de 1, 3, 7, 14 e 30 dias, ajustados por resposta. Essas funções dispensam serviços de IA generativa.
- O cronômetro usa o tempo monotônico do aparelho. O app salva parciais quando sai de primeiro plano e a cada minuto enquanto está aberto. No mesmo ciclo de inicialização, a sessão continua mesmo com o processo encerrado. Se o celular reiniciar, confira o intervalo posterior à última parcial antes de salvar.

## Dados e permissões

- O Room mantém livros, leituras, sessões, preferências, notas e cartões. Os esquemas em `app/schemas` acompanham as migrações automáticas. Não há conta, sincronização, perfil público ou envio de notas a serviços de IA.
- A busca envia o texto ou o ISBN confirmado à [Open Library](https://openlibrary.org/dev/docs/api/search). A [BrasilAPI](https://brasilapi.com.br/docs#tag/ISBN) serve como alternativa por ISBN. As consultas usam uma memória temporária de até 20 resultados de pesquisa por 10 minutos. Capas de catálogo são carregadas da Open Library e podem ser substituídas por uma ilustração local se indisponíveis. As lombadas são composições tipográficas. A foto é analisada por modelos do ML Kit embarcados no aplicativo. O app usa a câmera e o seletor de fotos do sistema.
- O backup manual é JSON em texto simples. Guarde-o em local privado. O limite é 8 MiB e inclui histórico, anotações, avaliações, cartões e preferências do acervo. Ficam fora o cronômetro em andamento, as imagens e as configurações deste aparelho para widgets e avisos. Para incluir a sessão, finalize-a antes de exportar. A importação exige que o cronômetro esteja fechado.
- Na primeira abertura ou com estante vazia, a importação recupera também o plano e as preferências. Em acervo já preenchido, mantém o plano local e mescla registros compatíveis. Conflitos cancelam toda a importação. Não há sobrescrita automática.
- Os lembretes começam desativados. Ao ativar, o horário inicial é 8h, 14h ou 20h conforme o turno. Ele pode ser ajustado. O app pede a [permissão de notificação](https://developer.android.com/develop/ui/views/notifications/notification-permission) quando aplicável e usa um [alarme aproximado do Android](https://developer.android.com/develop/background-work/services/alarms). O sistema pode atrasar a entrega. Não há serviço contínuo.

## Widgets

| Meta do dia | Livro atual | Miniestante |
| --- | --- | --- |
| <img width="155" src="preview/widget-meta.png" alt="Tempo lido sobre a meta"> | <img width="310" src="preview/widget-livro.png" alt="Capa e progresso do livro"> | <img width="310" src="preview/widget-estante.png" alt="Seis livros da estante"> |

O toque leva ao painel de hoje, ao livro ou à estante. A opção de privacidade dos widgets esconde títulos e capas na tela inicial. As imagens acima foram renderizadas em teste com os layouts reais. As células e o espaço disponível variam com o launcher.

## Escolhas da versão pessoal

| Área | Implementação |
| --- | --- |
| Interface | Kotlin, Jetpack Compose, Material 3, quatro destinos e recursos em português. As fontes Lora e Source Sans 3 acompanham o APK. |
| Dados | Room v3, transações e validação ao importar. Preferências de avisos e privacidade dos widgets ficam no dispositivo. |
| Catálogo | Open Library por título, autor ou ISBN. BrasilAPI como alternativa por ISBN. Nenhuma chave externa é necessária. |
| Câmera | Captura de uma foto pelo Android, ou escolha de uma imagem. Leitura de EAN-13 e reconhecimento de texto em quatro rotações. O leitor escolhe o texto enviado e confirma a edição. |
| Tela inicial | Três widgets em `RemoteViews`. Atualização ao mudar os dados e pelo ciclo do launcher. |
| Story | O mesmo desenho em Canvas alimenta a prévia, o arquivo e o compartilhamento com acesso de leitura pelo `FileProvider`. |

O [plano inicial](../tasks/plan.md) descreve a arquitetura de longo prazo. Usar os seletores do sistema e `RemoteViews` nesta etapa reduz as dependências de câmera e widgets. A configuração de lint está fixada em 8.8.2 para compatibilidade com os analisadores de Lifecycle. O pacote e a assinatura definitivos de distribuição ainda estão em aberto.

## Verificação da versão 0.1.0

Em 24 de dezembro de 2026, a compilação gerou o APK de depuração e o de testes instrumentados. O pacote principal passou na verificação de assinatura v2 com `apksigner` e na checagem de alinhamento com `zipalign`. Abrange arm64-v8a, armeabi-v7a, x86 e x86_64.

Os 44 testes locais passaram, incluindo 15 de interface. Repeti a compilação em uma pasta vazia com o conteúdo versionado do commit `7d1f813` e o mesmo SDK. As 81 tarefas do Gradle foram executadas e os mesmos 44 testes passaram, sem exclusões.

O lint ficou com zero erros nas duas execuções. Na cópia limpa, os 13 avisos tratam de atributos de widgets nas versões anteriores à API 31, pesos de layout e carregamento de vetores. Na pasta de desenvolvimento, houve mais 24 avisos de versões de ferramentas e dependências e um de diretório local de recursos. O relatório fica em `app/build/reports/lint-results-debug.html`.

Uma verificação separada do cliente Kotlin com acesso à internet encontrou *Dom Casmurro* da L&PM pelo ISBN 9788525406798. O mesmo ISBN em dez dígitos reutilizou a consulta em memória. A pesquisa por título devolveu 12 resultados e a lista de edições carregou 50 registros, os limites por consulta. O número de páginas dessa edição ficou em aberto. Esse caso isolado não mede a cobertura do catálogo.

## Validação no aparelho

Os testes locais em Robolectric cobrem o fluxo de leitura e a interface em ambientes simulados de Android 8 e 15, incluindo larguras de 360, 412 e 600 dp e fonte a 200% em tela pequena. As capturas são produzidas em `app/build/preview/`. A validação de sensores e de integração com outros aplicativos exige um dispositivo.

| Verificação | Resultado esperado no aparelho |
| --- | --- |
| `connectedDebugAndroidTest` | Reconhecer um EAN-13 sem texto e uma lombada sintética vertical. Abrir o PNG exportado pelo provedor e rejeitar o compartilhamento da base privada. |
| Primeira leitura em modo avião | Cadastrar, ler, pausar, fechar o processo, reabrir, concluir e avaliar. Conferir se existe apenas uma sessão. |
| Reinício do celular | Iniciar o cronômetro, usar o app por um minuto, reiniciar e verificar a duração recuperada. Confirmar ou corrigir o valor antes de salvar. |
| Câmera e catálogo | Fotografar 30 exemplares em condições variadas. Registrar por exemplar se o título correspondeu, se o ISBN coincidiu com a edição e quando foi necessária correção. Verificar também a ausência de rede. |
| Widgets e lembretes | Redimensionar os três widgets, abrir seus atalhos, testar a opção de privacidade e observar a atualização após uma sessão. Permitir, negar e desligar o aviso diário. |
| Compartilhamento | Salvar os dois modelos. Conferir visualmente a margem do título, a nota e os campos ocultos. Abrir a prévia no destino escolhido sem publicar. |
| Backup | Exportar uma cópia, restaurar em outro dispositivo e comparar os dados. Testar conflito sem perder o conteúdo atual. |
| Acessibilidade | Usar TalkBack na lista, na avaliação e no cronômetro. Conferir foco, rotação, teclado e contraste em luz natural. |
