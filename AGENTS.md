# Reading Max

## Continuidade pelo GitHub Issues

Use as issues de `brunoproencadev/reading-max` para registrar e retomar o trabalho. A [issue #1](https://github.com/brunoproencadev/reading-max/issues/1) acompanha a versão Android 0.2.0.

- Ao retomar uma tarefa, leia a issue correspondente e os comentários mais recentes. Confira a branch, o estado do Git e os commits antes de decidir o próximo passo.
- Reaproveite a issue da entrega. Para uma frente nova, procure uma issue existente antes de abrir outra.
- A cada marco, registre as decisões relevantes, o commit e a branch enviados, as verificações realizadas, os limites da validação e o próximo passo. Se houver interrupção, deixe registrado o que ainda falta fazer.
- Este repositório é público. Preserve dados pessoais, caminhos locais, credenciais, fotos do acervo e referências privadas fora das issues e dos commits.

```sh
gh issue list --repo brunoproencadev/reading-max --state open
gh issue view 1 --repo brunoproencadev/reading-max --comments
git status --short --branch
git log -6 --oneline
```

## Entregas

Faça commits pequenos em Conventional Commits. Envie os commits da etapa à branch de trabalho antes de iniciar a próxima. Relacione os commits à issue da entrega e diferencie testes locais, testes em aparelho e publicação.
