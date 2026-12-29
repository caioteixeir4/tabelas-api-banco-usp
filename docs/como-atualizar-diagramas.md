# Como atualizar os diagramas

Mudou uma tabela, um campo ou um fluxo? Siga a receita abaixo. **Um teste confere os desenhos** e diz o que
ficou para trás, então não é preciso lembrar de tudo:

```powershell
mvn test "-Dtest=Diagramas*Test"
```

- `DiagramasTest` confere os desenhos e as cores. Não precisa de banco e também roda no GitHub.
- `DiagramasBancoTest` compara o diagrama com o Oracle. Precisa do ambiente no ar, como os outros testes de
  integração (ver o [README](../README.md)).

O que o teste **não** vê: se o texto e os fluxos ainda contam o que o código faz. Isso é leitura sua.

## Mudou isto, mexa aqui

| O que mudou | Onde mexer | O teste avisa? |
|---|---|---|
| Campo | `diagrama-tabelas.html` | sim, e dá a linha pronta para colar |
| Tabela | `diagrama-tabelas.html` e `modelo-de-dados.md` | sim |
| Campo ou tabela que aparece nos desenhos 4 e 5 | `diagramas.md` | sim, se o nome, o tipo ou a chave não baterem |
| Fluxo (login, sessão, permissão) | `diagramas.md`; se for rota ou regra, também `api-e-regras.md` | não |
| Conta, schema ou script do banco | `infra/docs/arquitetura.md`, no `regras-banco-usp` | não |
| Filtro ou rota do BFF | `README.md` do `bff-banco-usp` | não |

## Campo novo

1. **Crie no banco.** Cadastros (`EMPRESA`, `FILIAL`, `PESSOA`, `CONTATO`, `ENDERECO`): uma migração nova em
   `src/main/resources/db/migration`, com o próximo número (hoje, `V7__o_que_muda.sql`). Nunca edite uma
   migração que já rodou. Login, sessão e log: um script novo em `infra/oracle-init`, no `regras-banco-usp`
   (hoje, `21_...sql`), aplicado também à mão, porque a pasta só roda sozinha no primeiro boot.
2. **Rode o teste.** Ele responde com a linha pronta:

   ```text
   campo novo em PESSOA, falta no desenho. Cole em "campos": { "n": "APELIDO", "t": "VARCHAR2(60)", "nulo": true }
   ```

3. **Cole** na tabela, dentro de `"campos"`, em [`diagrama-tabelas.html`](diagrama-tabelas.html). Se o campo
   precisar de explicação, acrescente `"nota": "..."`.
4. **É chave estrangeira?** Acrescente também a linha em `"relacoes"`, no mesmo quadro. Se a tabela apontada é
   de outro quadro, use a cópia dela, que termina em `_REF` (`EMPRESA_REF`), nos dois lugares. Se a cópia não
   existe, copie uma do mesmo arquivo: ela tem `"fantasma": true` e só a chave:

   ```text
   { "pai": "EMPRESA", "filho": "PESSOA", "fk": "EMPRESA_ID", "pk": "ID", "card": "1:N", "nome": "FK_PESSOA_EMPRESA" }
   ```

5. **Tem `CHECK`, índice ou chave com nome?** O teste lista os nomes. Cada um vira uma linha em
   `"restricoes"`, com a regra igual à que você escreveu no script:

   ```text
   { "tipo": "CHECK", "nome": "CK_PESSOA_TIPO", "regra": "TIPO IN ('CLIENTE', 'COLABORADOR')" }
   ```

6. **Rode o teste de novo.** Verde, acabou. Se o campo muda uma regra, conte em
   [`modelo-de-dados.md`](modelo-de-dados.md).

O desenho 4 ou 5 de [`diagramas.md`](diagramas.md) só recebe o campo se ele ajudar a entender a tabela: ali
ficam os principais, e a lista completa é a do HTML.

## Dado que nem todo cargo pode ver

Um campo sigiloso (faturamento, limite de crédito) precisa da sua própria permissão, para o administrador da
empresa escolher quem o vê. Além do passo a passo do campo novo:

1. **Permissão no banco:** uma linha na lista do `14_autorizacao.sql`, no `regras-banco-usp`, com a última coluna
   em `NULL` (ninguém herda: só o administrador vê, até marcar em outro cargo). Reaplique o script à mão.
2. **API:** a constante em `Permissoes`; em `VisaoDePessoas`, um método como `documento()`, o nome do campo em
   `ocultos()` e a ordenação; em `PessoaResponse`, `visao.faturamento() ? pessoa.getFaturamento() : null`. Na
   alteração, quem não vê o campo não pode mexer nele (`PessoaService.atualizar`).
3. **Tela:** em `cadastros.js`, no `bff-banco-usp`, o texto em `TEXTO_DA_PERMISSAO`, o código em
   `GRUPOS_DE_PERMISSAO` e em `DEPENDE_DE`.
4. **Testes:** o `VisaoDePessoasApiTest` acusa o campo da resposta que ninguém classificou, e o
   `Test-Autorizacao.ps1` tem a lista das permissões.
5. **Documentação:** a tabela "O que cada cargo vê das pessoas", em [`api-e-regras.md`](api-e-regras.md).

## Tabela nova

1. **Crie no banco**, no mesmo lugar do campo novo. Um cadastro também precisa entrar no filtro da equipe de
   Infra (`19_vpd_infra.sql`, no `regras-banco-usp`, reaplicado à mão). Uma tabela de login, sessão ou log
   precisa do `GRANT` para o schema `_APP` no mesmo script: sem ele, nem a API nem o teste a enxergam.
2. **Copie este trecho** para `"tabelas"`, no quadro certo do [`diagrama-tabelas.html`](diagrama-tabelas.html).
   O `schema` é `padrao`, `login`, `sessao` ou `log`:

   ```text
   {
     "id": "CONTRATO", "nome": "CONTRATO", "schema": "padrao",
     "desc": "o que a tabela guarda, em uma linha",
     "campos": [
       { "n": "ID", "t": "NUMBER", "pk": true, "ident": true }
     ],
     "restricoes": [
       { "tipo": "PK", "nome": "PK_CONTRATO", "regra": "ID" }
     ]
   }
   ```

3. **Escolha o lugar:** ponha o `id` em uma das `"colunas"` do mesmo quadro. É a posição na tela.
4. **Rode o teste** e cole os campos que ele listar, como no campo novo.
5. **Acrescente a tabela** na "Visão geral" de [`modelo-de-dados.md`](modelo-de-dados.md) e some um na
   contagem ("São 27 tabelas de negócio").
6. **Abra o HTML no navegador** e veja se as linhas ficaram legíveis.

## Fluxo novo ou alterado

1. Escreva o desenho em um bloco `mermaid`, começando pela linha padrão abaixo.
2. Pinte as caixas pelo **significado**, com a tabela de cores.
3. Rode o teste das cores e olhe o desenho no GitHub, no tema claro e no escuro.

Para caber na página: até umas 15 caixas, 5 participantes e frases curtas. Passou disso, são dois desenhos.

## As cores

**Uma cor, um significado, em todos os desenhos dos três repositórios.** Não se escolhe cor por gosto: se
nenhuma servir, o que falta é decidir o que a caixa é.

| Cor | Classe | Quer dizer | Definição (copie para o fim do bloco) |
|---|---|---|---|
| Azul | `pessoa` | gente, ou o navegador e a conta dela | `classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a` |
| Verde-água | `servico` | parte do sistema: API, BFF, script, gatilho, defesa | `classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b` |
| Roxo | `dado` | onde o dado fica guardado: tabela, schema, cofre | `classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e` |
| Cinza | `externo` | de fora do sistema, ou o que chega de fora | `classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631` |
| Amarelo | `pergunta` | uma decisão (o losango) | `classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900` |
| Verde | `bom` | aceito, deu certo | `classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18` |
| Laranja | `meio` | falta um passo | `classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000` |
| Vermelho | `ruim` | recusado, encerrado | `classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d` |

- **Fluxograma:** a classe vai logo depois da caixa: `API["API"]:::servico`.
- **Tabelas e estados:** a classe vai no fim do bloco: `class PESSOA,FILIAL dado`. Tabela é sempre `dado`.
- **Conversa entre partes:** cada participante fica dentro de um `box` da cor do que ele é (pessoa
  `rgb(207, 224, 255)`, sistema `rgb(191, 234, 228)`, dado `rgb(221, 208, 251)`). As etapas usam sempre o
  mesmo fundo neutro, `rect rgb(246, 248, 251)`.
- **Quadro que agrupa caixas** (`subgraph`): sem cor própria. Quem tem cor é a caixa.

Linha padrão, a primeira de todo bloco nos `.md`, igual em todos. É ela que deixa o desenho legível no tema
claro e no escuro. A página `resumo-visual.html`, do `regras-banco-usp`, usa os mesmos valores no script do fim
do arquivo, e o teste não a confere:

```text
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
```
