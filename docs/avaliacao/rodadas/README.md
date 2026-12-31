# Histórico das rodadas da avaliação

Toda vez que o [roteiro](../../../scripts/avaliar-cenarios.ps1) roda, ele grava uma pasta nova aqui e uma linha no
fim da tabela, inclusive quando algum cenário reprova ou a rodada é interrompida. **Nenhuma linha se apaga.** O
método está em [`avaliacao.md`](../../avaliacao.md).

- **Preliminar:** serve para ajustar o roteiro e o protótipo. É o tipo de toda rodada, se nada for dito.
- **Definitiva** (`-Definitiva`): a que avalia a hipótese do projeto de pesquisa. Ainda não houve nenhuma.

As seis primeiras linhas foram reunidas depois, em 31/12/2026: até ali, uma rodada apagava o relatório da
anterior. Da primeira sobrou só o resultado; a trilha das seis continua no banco. Elas também usaram a conferência
antiga, que aceitava um pedaço da linha da trilha como prova.

- `AVAL930695`: o C11 reprovou porque o registro que ele pedia não estava na trilha com aquele IP. O cenário foi
  refeito.
- `AVAL960786`: o C34 reprovou porque quem registra a ativação do 2FA é um gatilho do banco, que não conhece o IP.
  O roteiro passou a procurar essa linha pelo conteúdo.
- `AVAL804945`, `AVAL669509` e `AVAL223209`: rodadas **sabotadas de propósito**, com cópias alteradas do roteiro,
  para provar que ele reprova quando deve e que registra a própria queda. Não dizem nada sobre o protótipo.

| Rodada | Quando | Tipo | Resultado | O que foi avaliado |
|---|---|---|---|---|
| AVAL930695 | 29/12/2026 02:30 | preliminar | **27 de 28**; reprovados: C11 | o que virou o commit a6402ba |
| [AVAL356683](2026-12-29_0230_AVAL356683/resultado.md) | 29/12/2026 02:30 | preliminar | 28 de 28 | o que virou o commit a6402ba |
| [AVAL960786](2026-12-31_1144_AVAL960786/resultado.md) | 31/12/2026 11:44 | preliminar | **40 de 41**; reprovados: C34 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| [AVAL310819](2026-12-31_1145_AVAL310819/resultado.md) | 31/12/2026 11:45 | preliminar | 41 de 41 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| [AVAL804945](2026-12-31_1145_AVAL804945/resultado.md) | 31/12/2026 11:45 | sabotada | **36 de 41**; reprovados: C32, C33, C36, C38, C40 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| [AVAL362472](2026-12-31_1147_AVAL362472/resultado.md) | 31/12/2026 11:47 | preliminar | 41 de 41 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| [AVAL669509](2026-12-31_1552_AVAL669509/resultado.md) | 31/12/2026 15:52 | sabotada | **38 de 41**; reprovados: C01, C02, C06 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| AVAL223209 | 31/12/2026 15:53 | sabotada | **interrompida** depois do C12 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
| [AVAL847956](2026-12-31_1553_AVAL847956/resultado.md) | 31/12/2026 15:53 | preliminar | 41 de 41 | commit b65e93d com mudanças sem commit; imagem 38c7812bd542 |
