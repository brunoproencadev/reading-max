# Imagens de demonstração

As capturas do guia mostram a interface do Android com uma biblioteca de teste. As digitalizações em [`app/src/test/resources/editions`](../../app/src/test/resources/editions) servem para conferir proporções, cores, navegação e exportação. O APK inclui apenas as prévias reduzidas dos widgets geradas por `WidgetTest`. As imagens em resolução original ficam nos testes. Os registros abaixo no Wikimedia Commons identificam as obras como de domínio público.

| Arquivo de teste | Edição e crédito | Registro da imagem |
| --- | --- | --- |
| `paulicea.jpg` | *Paulicea Desvairada*, Mário de Andrade, 1922. Acervo da Biblioteca Brasiliana Guita e José Mindlin da USP. | [Capa e descrição da edição](https://commons.wikimedia.org/wiki/File%3ACapa_-_Paulicea_Desvairada_%281922%29.jpg) |
| `jungle.jpg` | *The Jungle Book*, Rudyard Kipling, The Century Co., 1894. | [Capa da edição americana](https://commons.wikimedia.org/wiki/File%3AThe_Jungle_Book_%281894%29_cover.jpg) |
| `oz.jpg` | *The Wonderful Wizard of Oz*, L. Frank Baum, 1900. Arte de W. W. Denslow. | [Capa da primeira edição](https://commons.wikimedia.org/wiki/File%3AThe_Wonderful_Wizard_of_Oz_first_edition_cover.jpg) |
| `negrinha.jpg` | *Negrinha*, Monteiro Lobato, 1920. Digitalização do Internet Archive. | [Capa e exemplar de origem](https://commons.wikimedia.org/wiki/File%3ANegrinha_%281920%29_-_Capa.jpg) |
| `viagens.jpg` | *Viagens aventurosas de Felício e Felizarda ao Brasil*, Ana de Castro Osório. | [Capa e ficha de origem](https://commons.wikimedia.org/wiki/File%3AViagens_aventurosas_de_Felicio_e_Felizarda_ao_Brasil%2C_de_Ana_de_Castro_Osorio.jpg) |

Os primeiros três arquivos usam a resolução de 960 pixels de largura do Wikimedia Commons. As telas preservam a proporção de cada capa. Sem uma foto independente da lombada, o livro em destaque mostra as páginas. A vista de lombadas usa etiquetas de leitura quando a fotografia da lateral está ausente.

*Cartas de Clara* é um exemplo fictício de livro sem imagem. As sessões, posições de leitura, notas e avaliações das capturas são simuladas. A biblioteca pessoal começa vazia.

## Cenários da estante

As texturas são mapas de cor de 1024 × 1024 px. Os arquivos JPEG de origem foram convertidos em WebP com qualidade 86 e mantêm a resolução. A iluminação, os tons e a escala são aplicados no Android. As três imagens ocupam juntas 622.480 bytes no [catálogo da estante](../../app/src/main/assets/shelf).

| Arquivo | Material e autoria | Uso | Licença |
| --- | --- | --- | --- |
| `plaster.webp` | [Plaster 001](https://ambientcg.com/view?id=Plaster001), ambientCG | Reboco claro e Verde de estudo | [CC0, ambientCG](https://docs.ambientcg.com/license/) |
| `linen.webp` | [Fabric 030](https://ambientcg.com/view?id=Fabric030), ambientCG | Linho natural | [CC0, ambientCG](https://docs.ambientcg.com/license/) |
| `wood.webp` | [Wooden Planks](https://polyhaven.com/a/wooden_planks), fotografia de Charlotte Baglioni e processamento de Dario Barresi | Madeira escura | [CC0, Poly Haven](https://polyhaven.com/license) |

O vaso de cerâmica e o relógio de mesa são modelos originais do Reading Max. O [script para Blender 4.4](../../tools/render_shelf.py) constrói a geometria, os materiais e o estúdio. O Cycles renderiza três posições de cada peça com fundo transparente em WebP de 400 × 480 px. Para gerar novamente os seis arquivos na raiz do repositório, execute o comando abaixo. O app usa as imagens locais sem precisar de Blender no aparelho.

```sh
blender -b --factory-startup -t 5 --python-exit-code 1 -P tools/render_shelf.py -- app/src/main/assets/shelf
```
