# Reading Max — visão do produto

## Proposta confirmada

O Reading Max ajuda pessoas a criar e manter o hábito de ler, acompanhar a quantidade de leitura, reter aprendizados e celebrar uma trajetória literária. A primeira pessoa usuária será o criador do projeto. O projeto começa gratuito, para Android, com uma base preparada para receber outros leitores. A interface inicial será em português brasileiro e o catálogo aceitará obras de vários idiomas.

**Promessa de marca:** Leia com intenção. Guarde o que importa.

### Perfis

| Leitor | Necessidade | Resultado |
|---|---|---|
| Iniciante | Encontrar tempo, escolher livros e formar hábito | Uma próxima ação atingível por dia |
| Frequente | Medir ritmo e evoluir compreensão | Plano calibrado e revisão de conhecimentos |
| Colecionador | Catalogar, organizar, avaliar e compartilhar | Uma biblioteca pessoal fiel à sua coleção |

Os perfis combinam-se. A personalização começa durante o onboarding e pode ser alterada a qualquer momento.

## Jornada principal

1. **Começar.** Informar gêneros favoritos, objetivos, turnos preferidos, minutos disponíveis por dia da semana, formatos utilizados, obras concluídas nos últimos 12 meses (inclusive zero ou desconhecido) e livros atuais.
2. **Organizar.** Cadastrar manualmente ou buscar título, autor, ISBN, capa e lombada. Confirmar edição e formato; classificar em quero ler, lendo, pausado, concluído ou abandonado. Marcar posse física/digital separadamente.
3. **Planejar.** Ver metas diárias, sugestão de próximo livro, previsão de conclusão e faixa de obras que poderá ler nos próximos 12 meses. Ajustar dias, prioridades e metas. Aceitar uma proposta gera uma nova versão do plano.
4. **Ler.** Iniciar cronômetro ou registrar manualmente sessão realizada em livro físico, Kindle, PDF, e-book ou audiolivro externo. Pausar, retomar, encerrar, corrigir ou excluir uma sessão. Anotar progresso (página, porcentagem ou posição de áudio) e aprendizados.
5. **Recordar.** Registrar nota, trecho ou resumo pessoal, criar cartões de revisão e responder perguntas adaptadas ao gênero. Pedir ajuda à IA através de conteúdo autorizado e limitado ao ponto da leitura.
6. **Concluir.** Confirmar conclusão, avaliar em escala de 1–5 estrelas, escrever avaliação opcional, compartilhar um card vertical e decidir a próxima leitura.
7. **Voltar.** Acompanhar metas, evolução, histórico, revisões pendentes e estante. Widgets e lembretes opcionais tornam a próxima ação acessível no Android.

## Requisitos funcionais

| ID | Capacidade | Comportamento verificável | Fase |
|---|---|---|---|
| RF01 | Perfil e disponibilidade | Dias e turnos configuráveis, histórico de 12 meses, preferências editáveis | 1 |
| RF02 | Biblioteca | Cadastro manual, pesquisa, edição, formatos, status, posse, filtros, releitura | 1 |
| RF03 | Sessões | Manual ou cronômetro persistente, progresso por unidade, edição/exclusão, pausa | 1 |
| RF04 | Plano adaptativo | Metas calculadas, previsão com incerteza, proposta de redistribuição aprovada pelo leitor | 1 |
| RF05 | Painel e estatísticas | Hoje personalizável, tempo, dias ativos, livros concluídos, páginas e áudio separados | 1 |
| RF06 | Offline e conta | Operações essenciais locais, sincronização por conta, exportação e recuperação | 2 |
| RF07 | Avaliação e Stories | Estrelas, texto opcional e imagem 1080×1920 com prévia | 2 |
| RF08 | Estante visual | Capas/lombadas, organização livre, ordenação, temas e decorações | 2 |
| RF09 | Widgets e lembretes | Progresso, livro, atalho de sessão, estante e lembretes configuráveis | 2 |
| RF10 | Reconhecimento | ISBN, capa, lombada e lote, revisão humana de resultados ambíguos | 3 |
| RF11 | Recomendações | Priorizar acervo opcionalmente, gêneros, avaliações, objetivos, disponibilidade | 3 |
| RF12 | Retenção | Notas, resumos, destaques, cartões manuais, revisão espaçada e histórico | 3 |
| RF13 | Assistente de IA | Perguntas, cartões, conversa, explicações e fontes autorizadas com controle de spoilers | 4 |
| RF14 | Identidade pública | Perfil e estantes públicos opcionais, descoberta de leitores e revogação | 4 |

## Regras de negócio

- **Obra, edição, exemplar e leitura:** a obra agrupa edições diferentes; a edição contém ISBN, idioma, editora, ano, formato e extensão; o item de acervo identifica a posse ou intenção de leitura; cada tentativa de leitura possui progresso e sessões próprios. Uma releitura pode contar como nova conclusão sem criar outro exemplar.
- **Progresso:** usar unidade do formato, com posição absoluta e extensão opcional. Páginas inteiras, porcentagem de 0 a 100 ou minutos de áudio. É permitido corrigir um registro ou voltar a um trecho. A conclusão acontece por confirmação explícita; a posição final oferece a ação de concluir.
- **Histórico:** sessões finalizadas são registros com data, duração ativa e progresso. Alterações recalculam agregados; progresso retroativo exige revisão do valor atual se houver sessões posteriores. Pausas encerram o intervalo ativo. Excluir uma sessão deve ajustar as estatísticas e previsão.
- **Metas:** disponibilidade zero equivale a um dia de descanso. Mudanças de plano preservam histórico. Quando um leitor ficar atrasado, sugerir redistribuição e possibilidade de reduzir a meta; a meta anterior continua vigente até sua decisão.
- **Estatísticas:** somar minutos ativos de leitura de texto e de escuta em categorias distintas. Contar conclusões por tentativas terminadas, exibir obras únicas separadamente. Histórico informado no onboarding serve como referência para projeção e não gera sessões ou avaliações fictícias.
- **Recomendações:** combinar gêneros, avaliações, tempo necessário, objetivos, idioma, indisponibilidade e preferência por acervo. Explicar motivos; permitir rejeitar títulos e evitar sugestões duplicadas de obras já lidas, salvo intenção de releitura.
- **Conteúdo:** distinguir nota pessoal, transcrição de trecho e conteúdo externo. Revisão manual deve funcionar sem IA. Questões sobre ficção focam personagens, enredo e interpretação até o progresso atual, enquanto não ficção pode focar conceitos, aplicação e explicação.
- **Compartilhamento:** mostrar prévia, escolher informações públicas, gerar imagem local e abrir compartilhamento do Android. Perfil privado por padrão; publicação explícita de estantes, avaliações e dados escolhidos. Descoberta de leitores sem feed, seguidores ou comentários nesta visão.

## Indicadores iniciais

Medir para uso pessoal com dados reais, sem criar metas de adesão arbitrárias. Após uma primeira semana e novamente após 30 dias, observar:

- Minutos ativos de leitura e escuta por semana; dias de leitura em relação aos dias planejados.
- Quantidade de sessões registradas, precisão percebida das previsões e frequência de ajustes de plano.
- Leituras finalizadas e projeção anual comparada ao histórico declarado.
- Notas e revisões realizadas; taxa de acerto de cartões antes da resposta e evolução por conceito.
- Tempo necessário para cadastrar livro, iniciar sessão e encerrar sessão; precisão da edição confirmada no leitor de câmera.
- Utilidade percebida da estante, dos widgets e do card compartilhável.

## Hipóteses a validar

| Hipótese | Experimento |
|---|---|
| Metas adaptativas ajudam a manter a rotina | Utilizar plano por 30 dias e observar aderência e ajustes |
| Registrar sessão é sustentável durante toda leitura | Teste cotidiano em situações reais, inclusive offline e com pausas |
| Revisões melhoram a lembrança dos conceitos importantes | Comparar respostas iniciais e revisões após 7/21 dias |
| Catálogo identifica suficientemente bem edições brasileiras | Testar amostra de 30 livros próprios, incluindo antigos e importados |
| Estante visual é parte importante da motivação | Comparar uso da estante gráfica com a lista acessível |

## Escopo de uso

O Reading Max acompanha leituras feitas em outros lugares. A primeira versão funcional concentra-se em biblioteca, sessões, planejamento e progresso. O produto completo inclui os demais requisitos nas fases documentadas. A infraestrutura começa em serviços gratuitos e processamento local, com contratação de recursos conforme demanda comprovada. A abertura a novos usuários dependerá de validação do uso pessoal, proteção de dados, custos e qualidade das integrações.
