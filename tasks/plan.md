# Plano de construção — Reading Max

Fonte de requisitos: [visão do produto](../docs/product.md). Base visual: [design system](../docs/design-system.md).

## Decisões técnicas

| Camada | Proposta | Motivo |
|---|---|---|
| Android | Kotlin, Jetpack Compose, Material 3, Navigation Compose | Integração com câmera, widgets, notificações e experiência nativa |
| Estado | ViewModel, StateFlow, coroutines, fluxo unidirecional | Estado observável, lógica testável e independência da tela |
| Persistência | Room, DataStore para configurações do dispositivo | Dados pessoais estruturados, transações, migrações e operações offline |
| Sincronização | Firebase Auth e Cloud Firestore, WorkManager para fila durável | Backend gerenciado, autenticação e sincronização sob demanda |
| Catálogo | Google Books como fonte inicial, Open Library para consultas pontuais | ISBN, título, autor, idioma, extensão e capas conforme disponibilidade |
| Rede | OkHttp/Retrofit ou cliente já adotado no projeto; Coil para imagens | Cache, timeouts, cancelamento e imagens redimensionadas |
| Scanner | CameraX + ML Kit Barcode/Text Recognition, modelos locais | Leitura de ISBN e OCR sem enviar fotos para servidor |
| Widgets | Jetpack Glance; Android Notifications | Acesso a progresso e sessões na tela de início |
| Stories | Renderização de bitmap no Android, FileProvider, Sharesheet | Imagem exportável em resolução fixa sem processamento remoto |
| IA | Endpoint autenticado em função gerenciada, fornecedor escolhido após teste de qualidade/custo | Requisições por demanda, segredo no servidor e limite de consumo |

Escolher dependências estáveis compatíveis no momento do bootstrap, Gradle Version Catalog, minSdk inicial 26 (Android 8), targetSdk vigente na distribuição. A linguagem da interface será PT-BR; estruturar todos os textos em recursos localizáveis. A primeira versão pode ser instalada como APK em aparelho pessoal. O pacote definitivo e a assinatura de distribuição serão definidos antes de publicar. Começar com um módulo `app`; dividir por feature conforme tamanho real.

## Arquitetura

```mermaid
flowchart TD
  U[Compose / navegação / widgets Glance] --> V[ViewModels e ações]
  V --> R[Repositórios e regras de domínio Kotlin]
  R --> D[(Room: fonte dos dados pessoais)]
  R --> P[Motor de plano, projeções, revisões]
  R --> C[Catálogo: busca e cache]
  R --> M[CameraX + ML Kit]
  R --> S[Renderizador de Stories]
  D --> W[WorkManager / fila de sincronização]
  W <--> F[Firebase Auth + Firestore]
  R --> A[Endpoint IA autenticado]
  A --> L[Modelo e fontes autorizadas]
```

Repositórios expõem dados locais por Flow. Domínio concentra cálculos puros sem SDK de plataforma. UI converte unidades apenas para apresentação. A câmera, widget e exportação acessam o mesmo domínio; não duplicam regras de progresso. O aplicativo começa com persistência local e sincroniza na fase 2. A autenticação será opcional para operações locais e necessária para sincronização e perfis públicos. A primeira sessão em um aparelho novo sem dados exige conexão para recuperar a conta; exibir status de recuperação.

### Organização sugerida

```text
app/src/main/java/.../readingmax/
  core/designsystem/       # MaterialTheme, tokens, componentes compartilhados
  core/data/               # Room, DAOs, entidades, conversões e sync
  core/domain/             # modelos, regras de progresso, cálculo e revisão
  feature/{home,library,reading,planning,insights,review,profile}/
  feature/{scanner,share,discover,assistant}/
  widget/                 # Glance e deep links
app/src/test/             # cálculos, regras, conversões, conflitos
app/src/androidTest/      # Room, navegação, câmera e fluxos em dispositivo
```

## Modelo de dados

IDs UUID gerados no dispositivo para entidades pessoais. Datas em UTC, fuso IANA original de sessões e calendário local para metas. Entidades pessoais associadas à identidade local e, quando sincronizadas, ao UID autenticado. Extensão nula indica desconhecida.

| Entidade | Campos essenciais e relações |
|---|---|
| `ReaderProfile` | ID, idioma, gêneros, objetivos, formatos, fuso, histórico declarado 12 meses e data de referência |
| `Availability` | Reader, dia da semana, minutos, turno; disponibilidade pode ser zero |
| `Work` | ID, título canônico, autores, tags, IDs externos |
| `Edition` | Work, ISBN-10/13 normalizado quando válido, editora, ano, idioma, extensão, unidade, origem e capa |
| `LibraryItem` | Reader, Edition, status de posse, posição de estante, data de inclusão |
| `Reading` | LibraryItem, tentativa, status, progresso inicial/atual, início, término, extensão daquela leitura |
| `ReadingSession` | Reading, UUID, início/fim, fuso, duração ativa, posição inicial/final, unidade, origem, revisão |
| `ActiveSession` | Reading, estado, intervalos confirmados, timestamp de retomada e dados de recuperação |
| `ReadingPlan` | Reader, início, horizonte, versão, objetivo, status e premissas |
| `PlanDay` | Plan, data local, minutos, leitura alvo e unidade opcional |
| `Shelf` / `ShelfPlacement` | Reader, nome, tema, item, ordem, visual capa/lombada, visibilidade |
| `BookReview` | Reading, nota de 1–5, texto, data, visibilidade |
| `Note` | Reading, tipo, texto, referência/posição, origem do trecho |
| `ReviewCard` / `ReviewAttempt` | Note/Reading, pergunta, resposta, fonte, dificuldade, vencimento e histórico |
| `RecommendationFeedback` | Reader, Work, aceitação, rejeição, data |
| `PublicProfile` | UID, nome exibido, avatar se escolhido, estantes e avaliações publicadas |
| `SyncMutation` | Registro, tipo, UUID da mutação, versão base e payload; fila local |

Status e formato são domínios independentes. ISBN é evidência da edição; edições sem ISBN têm ID interno e confirmação. Uma obra pode ter várias edições e leituras simultâneas, inclusive formatos diferentes. A origem dos metadados e da capa deve ser registrada. Deduplicar por ISBN validado e identidade da fonte quando disponível; títulos semelhantes geram sugestão de possível duplicidade. Configurações de notificações e tema podem ficar locais até haver necessidade de sincronizá-las.

### Sincronização e recuperação

- Separar os dados por conta. A vinculação do acervo local a uma conta é uma ação explícita; caso a conta já contenha histórico, mostrar prévia da mescla antes de aplicar.
- Gravação local de entidade e mutação na mesma transação Room. Worker único por conta com rede, retries e timeout; estado pendente/erro/sincronizado observável.
- Firestore organiza coleções sob `users/{uid}`. Gravações remotas utilizam ID estável, versão monotônica e última mutação; transação online compara versão de base. Repetir uma mutação confirmada não cria outra sessão. Exclusões mantêm tombstones até política segura de limpeza.
- Buscar mudanças e reconciliar por ID. Para o pequeno acervo inicial, reconciliar coleção completa, paginada; posteriormente usar cursor por versão de atualização. Conflitos de edição simultânea preservam as duas versões para resolução quando os dados divergirem. Sessões distintas coexistem. Durante sincronização, alterações locais pendentes não são sobrescritas por uma versão remota antiga.
- Fontes de verdade dos agregados são sessões e leituras. Progresso derivado do histórico ordenado e correções explícitas. Não sincronizar métricas derivadas independentes que possam divergir.
- Ao sair da conta, oferecer exportação/sincronização das pendências antes de remover a associação local. Prevenir acesso a cache de outra conta. Exportação JSON versionada e importação validada com confirmação de fusão; mídias locais copiadas por ID quando solicitado.
- Regras Firestore conferem UID autenticado, campos e tipos permitidos, limites de texto, versão e identidade. O perfil público utiliza documentos de projeção com campos mínimos e publicação explícita, com revogação/remoção testáveis. Incluem testes no Emulator Suite de isolamento entre contas.

## Cálculos determinísticos

### Sessões e ritmo

`minutos ativos = soma dos intervalos efetivamente em leitura`. Usar relógio monotônico durante execução e checkpoints persistentes para recuperar sessões após encerramento do processo. Se o dispositivo reiniciar ou houver inconsistência de relógio, recuperar registro parcial e pedir confirmação da duração. Uma sessão retomada abre intervalo novo. A confirmação grava sessão uma vez e limpa o rascunho atomicamente. Variações negativas de posição são correções/releituras, permanecem auditáveis e não entram como velocidade positiva.

Para cada unidade e formato, `ritmo = soma dos deltas positivos / soma dos minutos ativos` das sessões válidas recentes (janela inicial de 30 dias; ponderar por tempo). Excluir correções, sessões sem duração ou progresso comparável. Estimativa para obra com extensão conhecida = `restante / ritmo`. Áudio usa minutos de conteúdo por minuto de escuta, ajustado pelo histórico e velocidade declarada. Não misturar páginas de edições diferentes como se fossem equivalentes. Com porcentagem, estimar dentro da própria leitura ou converter para tempo somente com referência adequada. Amostra insuficiente usa uma taxa informada/calibrada em uma sessão inicial, marcada como baixa confiança. Sem extensão ou referência, permitir meta em minutos e mostrar previsão indisponível.

### Planejamento

1. Distribuir a disponibilidade semanal informada pelos dias e turnos, respeitando descanso. Considerar prioridade do usuário e tempo estimado de cada leitura. Dividir alocação entre leituras em curso e próximas da fila, com minutos inteiros.
2. Para cada dia, converter minutos em páginas/posição quando o ritmo for conhecido. Ajustar arredondamento pelo saldo restante; nunca ultrapassar extensão. Mostrar metas em minutos e, quando disponíveis, em unidades de progresso.
3. Aderência = minutos efetivos / minutos planejados em dias planejados recentes, limitada a 100% para previsão conservadora. Sem observações suficientes, trabalhar com cenário declarado e uma faixa indicativa; explicitar premissas.
4. Atraso → recomputar duração/prazo usando progresso real e disponibilidade futura. Se meta nova exigir mais tempo do que o disponível, indicar a diferença e oferecer reduzir objetivo, aumentar tempo ou estender data. Aceitação grava versão nova começando no próximo período; histórico fica vinculável à versão original.

### Estimativa anual

`C = minutos disponíveis nos próximos 365 dias × aderência estimada`. Calcular `T` como duração típica por obra concluída quando houver dados suficientes de leituras completas e minutos registrados; caso contrário usar estimativa do tamanho/ritmo da fila escolhida. `projeção de capacidade = C / T`.

Incluir quantidade `H` de livros concluídos nos últimos 12 meses (declarada no onboarding, depois substituída por histórico observado para períodos cobertos; não somar períodos sobrepostos). Atribuir ao histórico peso inicial de 40% quando existir e reduzir seu peso conforme observações completas dos últimos 90 dias. Sem H conhecido, usar somente a capacidade. H=0 é informação válida. `projeção central = (1-pesoHistórico) × capacidade + pesoHistórico × H`. Se não houver T, apresentar histórico e uma solicitação de calibração. Exibir faixa arredondada para baixo a partir de cenários de aderência e duração (ex.: ritmo conservador, base e otimista), sempre explicando H e disponibilidade; nunca afirmar garantia. Revisar pesos com o uso real.

Exemplo ilustrativo: 30 min × 5 dias por semana × 52 semanas, aderência 80% → 6.240 min. Se a duração média for 480 min, capacidade = 13 livros. Com H = 8 e peso de 40%, centro = 11 livros aproximadamente. Testar casos de zero disponibilidade, histórico desconhecido, falta de extensão e valores inválidos.

### Recomendações e retenção

Recomendação inicial por pontuação de gêneros preferidos, obras favoritas, objetivo, adequação ao tempo e disponibilidade no acervo; regras transparentes e feedback negativo. Preferências, idioma e exclusão de livro já concluído são filtros explícitos. Testar rankings com fixtures estáveis. IA pode refinar explicação ou similaridade sem substituir cálculo básico.

Revisão inicial por intervalos explícitos (1, 3, 7, 14, 30 dias); lembrar com dificuldade faz avançar menos, esquecer retorna ao primeiro intervalo. Registrar cada resposta, data e próxima revisão. O algoritmo pode evoluir após observar resultados. Anotações e cartões manuais resolvem a função offline. A IA gera propostas de cartões revisáveis e respostas com referência ao material, sem converter automaticamente uma pergunta em cartão definitivo.

## Reconhecimento de livros

1. Validar dígito verificador e normalizar ISBN; consultar catálogo por ISBN exato. Se houver divergência, mostrar título, editora, ano, idioma, edição, capa e formato, incluindo a opção manual.
2. Em foto de capa ou lombada, OCR local com rotação/corte, normalização de texto e busca por combinação de título/autor/editora. Classificar candidatos pelo ISBN quando visível, similaridade de texto e atributos extraídos; confiança exibida como justificativa da correspondência. Título sozinho raramente resolve edição: solicitar o ISBN ou confirmação visual.
3. Lote: prova técnica com fotos próprias e diferentes iluminações. Detectar regiões das lombadas ou permitir delimitar recortes pelo usuário, processar OCR por região e confirmar os resultados individualmente numa fila. Livro ilegível continua pendente. Agrupar duplicidades sem descartar automaticamente.
4. Com permissão, guardar foto recortada da própria capa/lombada; caso contrário, descartar a foto de análise. Para visual de estante, usar imagem fornecida pelo usuário ou lombada ilustrada com título, cor, editora e proporção aproximada. Identificar a representação sintética na configuração do livro. Não prometer foto real da lombada quando catálogo só fornece capa.

## IA, privacidade e custos

- A IA entra na fase 4 para interpretar anotações, gerar exercícios, formular explicações, conversar e opcionalmente enriquecer candidatos ambíguos por visão. Progresso, metas, estatísticas, filtros, ISBN, intervalos básicos, notificações e Stories funcionam independentes de IA generativa.
- Enviar ao servidor somente o que o usuário selecionar, junto da obra/edição e limite de progresso. Autorizar extração local de trechos de arquivos próprios quando tecnicamente acessíveis. PDF/EPUB protegidos ou sem texto exigem entrada manual; não contornar DRM. Guardar referência da página/posição. Fontes externas limitam-se a acesso e uso autorizados.
- Contexto de chat deve incluir somente passagens pertinentes e anteriores ao progresso indicado. Quando um trecho não possui posição confirmada, pedir revisão antes de usar. O modelo recebe instrução explícita contra spoilers e deve indicar ausência de evidência. Validar saída estruturada, links/fontes e recusar referências inventadas. Testar spoilers e tentativas de induzir respostas alheias ao contexto.
- Endpoint autenticado valida UID, tamanho de arquivo, MIME real, entrada e limites. Segredos somente em ambiente de servidor, com quotas por conta e registro técnico sem notas privadas. Para scan, manter OCR no dispositivo e enviar somente consultas de metadados. Fotos de prateleira e conteúdo de livro não sobem automaticamente.
- Firestore possui franquia gratuita limitada. Na consulta atual, uma base elegível tem 1 GiB, 50 mil leituras/dia, 20 mil escritas/dia e 20 mil exclusões/dia. Backups gerenciados e certas operações exigem faturamento. Usar exportação local no início. Não habilitar faturamento ou contratar serviços antes de decisão explícita do usuário. A função de IA e armazenamento remoto de mídias ficam condicionados à avaliação de custo; mídia pode permanecer local no começo, com aviso e exportação. Monitorar uso por conta e cachear metadados respeitando termos dos fornecedores. [Preços do Firestore](https://firebase.google.com/docs/firestore/pricing) · [APIs Open Library](https://openlibrary.org/developers/api)

## Roadmap incremental

| Fase | Entrega utilizável | Dependências | Prova de saída |
|---|---|---|---|
| 0 — Fundação e provas | App instalável, tema, navegação; catálogo e câmera experimentais | Android Studio/SDK, aparelho de teste | Build, teste unitário e smoke em Android; amostra de livros catalogada |
| 1 — Uso pessoal | Onboarding, biblioteca e leitura manual/cronômetro, plano e painel | Fundação | Ciclo completo sem internet e reabertura após processo encerrado; plano recalculável |
| 2 — Estante e continuidade | Sincronização, estante visual, avaliação, Stories, widgets/avisos | Fase 1 | Restaurar conta em outro aparelho; card correto; widgets atualizados; estante editável |
| 3 — Descoberta e memória | OCR de lombada/capa/lote, sugestões, notas e revisão espaçada | Fases 1–2, validação de catálogo/câmera | Medir precisão/tempo com livros reais; exercícios e cartões funcionam offline |
| 4 — Assistente e perfis | IA contextual, importação selecionada de trechos, publicação e descoberta de estantes | Dados, revisão, auth e orçamento | Teste de fontes/spoilers, isolamento de contas e revogação de publicação |
| 5 — Distribuição | Acessibilidade, desempenho, estabilidade, políticas e revisão de custos para público | Fases anteriores | APK/AAB assinado, validação em dispositivo, Play Console quando houver decisão de publicar |

O [backlog](todo.md) contém os recortes executáveis. A ordem prioriza a primeira versão útil sem dependências remotas e valida cedo a cobertura de catálogo/edições e a câmera. Estimativa de esforço relativa: fase 0 pequena, fase 1 grande, fase 2 grande, fase 3 grande, fase 4 grande, fase 5 média. Estimativas de calendário dependem do tempo disponível e do hardware de teste; produzir estimativa revisada após as provas técnicas.

## Riscos e validação

| Risco | Critério de validação / mitigação |
|---|---|
| Catálogo incompleto de edições BR | 30 volumes conhecidos; medir resultados corretos por ISBN, candidatos plausíveis e ausência. Cadastro manual em todos os casos |
| OCR confunde edições | Amostra com 30 lombadas e 5 fotos de prateleira; reportar acerto de obra separado de edição; aceitação humana indispensável em ambiguidades |
| Perda de cronômetro/sessão | Testar pausa, processo encerrado, mudança de hora, reinício, save repetido e correção; nenhum registro duplicado |
| Dados offline conflitantes | Teste de dois dispositivos, retries, exclusões, sessão editada simultaneamente e troca de conta; histórico recuperável |
| IA alucina conteúdo ou revela spoilers | Dataset de anotações e capítulos conhecidos; registrar fidelidade às fontes, erros e spoilers; bloquear publicação automática de conteúdo gerado |
| Estante gráfica inacessível | Lista equivalente, TalkBack, fonte ampliada, reorganização por controles acessíveis |
| Limites de serviços e direitos de mídia | Medir requisições, manter atribuições e proveniência, verificar termos e autorização antes da publicação |
| Widgets e processos em segundo plano | Testar launcher real, redimensionamento, alterações de meta, falta de rede e restrições de bateria |

## Estratégia de teste e entrega

Gradle: `./gradlew testDebugUnitTest lintDebug assembleDebug` antes de cada checkpoint e `./gradlew connectedDebugAndroidTest` quando houver emulador/aparelho. Testes unitários de domínio com relógio controlável, testes Room de migração e idempotência, Compose UI para fluxo principal e acessibilidade, Firebase Emulator para isolamento, testes em Android físico para câmera, widgets, sessão persistente e compartilhamento. Fases de IA exigem casos anotados e rubricas antes de uso amplo. Manter fixtures de livros fictícios e imagens próprias para teste. Checkpoints do backlog são critérios de prontidão; iniciar a implementação após revisão do planejamento.

## Revisão visual da versão pessoal

A [proposta de edição física, estante e Story](visual-edicao-e-story.md) detalha a evolução da 0.1.0 a partir do teste de uso. Ela cobre a capa e a lombada do exemplar, a confirmação de edições de catálogo, a renderização tridimensional, o resumo do plano e a composição do Story. Os recortes estão no [backlog](todo.md#edições-físicas-e-experiência-visual).

## Referências técnicas consultadas

- [Android offline-first](https://developer.android.com/topic/architecture/data-layer/offline-first) · [WorkManager](https://developer.android.com/reference/androidx/work/WorkManager)
- [Material 3 no Compose](https://developer.android.com/develop/ui/compose/designsystems/material3) · [Acessibilidade no Compose](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
- [Firestore offline](https://firebase.google.com/docs/firestore/manage-data/enable-offline) · [Regras de segurança](https://firebase.google.com/docs/firestore/security/rules-conditions)
- [Google Books API](https://developers.google.com/books/docs/v1/using) · [Open Library Covers API](https://openlibrary.org/dev/docs/api/covers)
- [CameraX](https://developer.android.com/media/camera/camerax) · [ML Kit Barcode](https://developers.google.com/ml-kit/vision/barcode-scanning/android) · [ML Kit OCR](https://developers.google.com/ml-kit/vision/text-recognition/v2/android)
- [Jetpack Glance](https://developer.android.com/develop/ui/compose/glance) · [Android Sharesheet](https://developer.android.com/develop/ui/compose/sharing/send)
