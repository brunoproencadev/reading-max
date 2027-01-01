# Backlog de execução

O quadro mantém as dependências e os critérios do plano inicial. Os tamanhos S, M e L são relativos. Os testes de interface usam Robolectric. Os critérios que dependem de celular, contas ou uso prolongado continuam abertos.

## Situação da versão pessoal 0.2.0

A [issue #1](https://github.com/brunoproencadev/reading-max/issues/1) reúne a revisão enviada, os resultados de cada etapa e as verificações pendentes. A branch é [`feat/edicao-estante-story`](https://github.com/brunoproencadev/reading-max/tree/feat/edicao-estante-story). O APK de depuração é para uso pessoal.

| Recortes | Entrega local | Validação que falta |
| --- | --- | --- |
| 00–01 | Projeto Kotlin, temas, quatro destinos e ícone adaptativo. APK de debug e pacote de testes gerados. | Instalar no Android e conferir TalkBack e variações de launcher. |
| 02–03, 06, 21–22 | Catálogo com busca e confirmação, fotografia de um livro, EAN-13 e OCR local. Decodificação de fotos e seleção de texto testadas. | Executar o ML Kit em dispositivo, avaliar 30 livros do acervo e separar acerto de título e edição. |
| 04–05, 07–11 | Primeiro plano, acervo, sessões, cronômetro com recuperação, previsões e painel. Jornada offline até o primeiro Story verificada. | Reiniciar o aparelho durante uma leitura e observar o uso cotidiano. |
| 12 | Exportação JSON com restauração em transação e teste de conflitos. | Transferir uma cópia real para outro Android. |
| 15–18 | Estante com capas, vista mista, lombadas e lista, três ambientes, ordem persistente, releitura, estrelas, avaliações e dois modelos de Story. | Conferir acessibilidade e compartilhamento em aplicativos instalados. |
| 19–20 | Três widgets e aviso opcional de leitura e revisão. Testes de layout, permissão, privacidade, horários e cancelamento. | Validar redimensionamento e entrega em um launcher real. |
| 24–26 | Sugestões locais, notas, trechos digitados, resumos, cartões e revisões espaçadas. | Avaliar a seleção com uso real. Captura de trechos por foto permanece pendente. |
| 13–14, 23, 27–32 | Fases futuras de sincronização, captura em lote, importação de trechos, IA e perfis públicos. | Dependências e critérios abaixo. |
| 33–34 | Verificação inicial de larguras, fonte ampliada e tema. | Testes de desempenho, acessibilidade em aparelho e preparação da distribuição. |

Ver o [guia da versão Android](../docs/android.md) para executar os testes e o roteiro em aparelho.

## Edições físicas e experiência visual

A [especificação visual](visual-edicao-e-story.md) orienta a versão 0.2.0. Os registros a seguir identificam a primeira implementação de cada etapa e as correções posteriores.

| Etapa | Entrega na branch | Revisão inicial | Complementos |
| --- | --- | --- | --- |
| V1 | Conferência de edição, dados preenchidos e correção pelo menu do livro | `c455357` | `d3afb60` preserva créditos com e sem função identificada |
| V2 | Imagem por edição ou ISBN, recortes independentes de capa e lombada | `e17e30d` | `4dbc3fa` preserva o recorte na rotação e `2aa6564` testa o catálogo com rede |
| V3 | Exemplar em perspectiva, frente ampliada, estante e lista | `0e597a3` | `a45a01e` reduz memória, `01522a2` limpa os widgets em modo privado e `de6448e` sincroniza o redesenho das capas |
| V4 | Story em dois modelos com abertura opcional desligada inicialmente | `310ceb5` | `28bea73` ajusta margens e `46e3fae` compara o PNG salvo com a composição esperada |
| V5 | Rotina, histórico, primeiro livro opcional e previsão em faixa | `3038635` | `f1493b0` permite ir do resumo direto ao registro da primeira sessão |

- [x] Conferir ISBNs distintos da mesma obra, fotos locais, ausência de imagem e migrações do banco e do backup.
- [x] Testar filtros, vistas, troca de orientação, acessibilidade por lista, widgets e jornada do plano ao Story em Robolectric.
- [x] Compilar o app e os testes instrumentados, executar os testes locais e o lint e conferir o certificado e o alinhamento do APK.
- [ ] Conferir a atualização em Android com acervo existente, as duas edições físicas de uma obra, câmera e recorte.
- [ ] Medir fluidez no aparelho, revisar com TalkBack, redimensionar widgets em um launcher e conferir as duas composições no Instagram sem publicar. Seguir o [roteiro de validação](../docs/android.md#validação-no-aparelho).

## Critérios por fase

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 00 | Bootstrap Kotlin/Compose | — | app, Gradle · S | Projeto abre, compila, instala e inicia em Android; smoke do emulador/aparelho |
| 01 | Tema e navegação | 00 | design system, navigation · M | Claro/escuro, quatro destinos, ações acessíveis, teste de navegação e fonte ampliada |
| 02 | Prova catálogo ISBN e busca | 00 | catálogo · M | Teste de 30 livros próprios com resultados, lacunas e ausência de rede registrados |
| 03 | Prova câmera e OCR | 00 | scanner · M | Captura/barcode/OCR rotacionado em aparelho, amostra de lombadas; métrica de acerto |

### Checkpoint 0

- [ ] App instalável, navegação e tema reproduzem tokens.
- [ ] Catálogo e câmera avaliados com livros do usuário; limitações registradas.

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 04 | Onboarding e preferências | 01 | profile, data · M | Dias/turnos, gêneros, objetivos, histórico zero/desconhecido persistidos; teste Room e UI |
| 05 | Livro manual e detalhe | 01 | library, Room · M | Cadastrar/editar/remover edição, status, posse, lista e detalhe offline; testar ISBN e campos faltantes |
| 06 | Pesquisa de catálogo | 02,05 | library, catálogo · M | Buscar título/autor/ISBN, escolher edição, cache e fallback manual; testes de erro e duplicidade |
| 07 | Leitura e sessão manual | 05 | reading, data · M | Páginas, percentual e áudio; sessão, correção, releitura e cancelamento; testes de validação/agregados |
| 08 | Cronômetro persistente | 07 | reading · M | Pausa/retomada, encerramento de processo, retomada pós-reinício, confirmação única; teste relógio e dispositivo |
| 09 | Ritmo e previsão | 04,07 | planning, domain · M | Cálculos puros, baixa confiança e disponibilidade zero; fixtures e exemplos do plano |
| 10 | Plano e reajuste | 09 | planning, data · M | Gerar dias, sugestão por atraso, editar e confirmar versão; teste de capacidade e histórico |
| 11 | Hoje e estatísticas | 08,10 | home, insights · M | Próxima leitura, meta, ação de início, histórico, métricas e preferências de painel; teste de fluxo ponta a ponta |

### Checkpoint 1 — primeira versão pessoal

- [x] Planejar → cadastrar livro → ler → finalizar → consultar histórico funciona offline no teste de interface.
- [ ] Sessões manuais e timer sobrevivem à reinicialização sem duplicidade.
- [x] Previsões e ajuste usam disponibilidade, histórico informado e sessões registradas. Testes locais e lint passam sem erros.

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 12 | Exportação e importação | 11 | data · M | JSON versionado, fusão com IDs e validação, erro sem perder acervo; teste ida/volta |
| 13 | Conta e regras remotas | 12 | auth, Firestore · M | Login, vínculo escolhido, escopo por UID; teste Emulator de contas distintas |
| 14 | Fila de sync e conflitos | 13 | sync, Room · L | Reenvio idempotente, recuperar conta, editar offline, tombstones e conflitos visíveis; teste dois dispositivos |
| 15 | Estante visual | 05,11 | library, design · M | Capa/lombada, lista acessível, ordenação e abrir livro; teste toque/TalkBack |
| 16 | Temas da estante | 15 | library · M | Madeira/papel/noturno, customização, persistência e textura legível; teste claro/escuro |
| 17 | Avaliação | 07 | review · S | Concluir, estrelas 1–5 e avaliação editável; teste de releitura |
| 18 | Card de Stories | 17 | share · M | Prévia, campos opcionais, 1080×1920, captura sem cortes e share Android; teste bitmap/dispositivo |
| 19 | Widget atual e meta | 11 | widget · M | 2×2/4×2, atalho, progresso atualizado por sessão; teste em launcher real |
| 20 | Widget estante e lembretes | 15,19 | widget, notifications · M | Widget com livros, preferências de horário, cancelar aviso e permissão; teste redimensionamento |

### Checkpoint 2

- [ ] Restaurar acervo em segundo aparelho, testar edição concorrente e isolamento.
- [ ] Estante configurável e avaliação, imagem compartilhável e widgets exercitados em Android.

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 21 | Scanner de ISBN | 03,06 | scanner · M | Leitura local, ISBN verificado, seleção de edição; validar contra amostra conhecida |
| 22 | Capa e lombada | 21 | scanner · M | OCR local, candidatos e confirmação, entrada manual quando necessário; medir obra/edição separadamente |
| 23 | Foto de prateleira | 22 | scanner · L | Recortar múltiplas lombadas, fila de resultados, corrigir e confirmar individualmente; cinco fotos reais |
| 24 | Recomendações | 06,10 | discover · M | Escore por gosto, objetivos, acervo e feedback; explicação e ausência de duplicidades; testes ranking |
| 25 | Notas e destaques | 07 | retention · M | Nota, foto/trecho selecionado, posição, resumo e edição offline; teste persistência |
| 26 | Cartões manuais e revisão | 25 | retention · M | Criar pergunta, ocultar resposta, avaliar lembrança, vencimento; testes do calendário |

### Checkpoint 3

- [ ] Medir scanner em lote e confirmar manualmente resultados ambíguos.
- [x] Recomendações explicadas e notas, cartões e revisões operacionais offline.

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 27 | Importar trechos autorizados | 25 | retention · M | Seleção de trecho de PDF/EPUB acessível, posição e consentimento; importar sem texto falha de modo útil |
| 28 | Endpoint de IA | 13,26 | backend · M | Auth UID, limites por conta, segredos, validação e orçamento aprovado; testes de acesso e falhas |
| 29 | Perguntas e cartões assistidos | 27,28 | assistant · M | Cartões propostos vinculados à fonte/progresso, validação e edição humana; casos de qualidade e spoiler |
| 30 | Conversa contextual | 29 | assistant · M | Perguntas sobre obra, limitação de progresso, referências e resposta de incerteza; dataset de testes |
| 31 | Projeção pública | 14,16,17 | profile · M | Perfil privado por padrão, publicação/revogação explícita; teste de acesso e ausência de notas privadas |
| 32 | Descoberta de leitores | 31 | discover, profile · M | Busca somente por perfis/estantes públicos, abrir e denunciar/ocultar antes de abertura geral; testes de visibilidade |

### Checkpoint 4

- [ ] Avaliar fidelidade/evitação de spoilers com amostra anotada; respeitar custo configurado.
- [ ] Publicar estante de teste e revogar; verificar acesso sem autenticação e ausência de informação privada.

| ID | Recorte | Dep. | Área / tamanho | Critério de aceitação e verificação |
|---|---|---|---|---|
| 33 | Revisão de UX e desempenho | 11–32 | app · M | TalkBack, 200% texto, fontes, rede ruim, bateria, tempo de abertura e listas grandes |
| 34 | Preparar distribuição | 33 | release · M | APK/AAB assinado, exportação de dados, revisão de permissões e políticas, checklist de Play Console se aprovado |

### Checkpoint 5

- [ ] Build de distribuição e regressão; revisão de uso pessoal ao longo de 30 dias.
- [ ] Decisão do criador sobre abertura a outros usuários e habilitação de serviços pagos.
