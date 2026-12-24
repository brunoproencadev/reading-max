# Backlog de execução

Cada recorte só começa após dependências e deixa a aplicação executável. Tamanhos S/M/L são relativos; recortes L devem ser detalhados em tarefas menores antes de execução. Os testes indicados são para a implementação futura.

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

- [ ] Cadastrar livro → planejar → ler → finalizar → consultar histórico funciona offline.
- [ ] Sessões manuais e timer sobrevivem à reinicialização sem duplicidade.
- [ ] Previsões e ajuste usam metas, disponibilidade e histórico real; testes unitários e lint passam.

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
- [ ] Recomendações explicadas e notas/cartões/revisões operacionais offline.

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
