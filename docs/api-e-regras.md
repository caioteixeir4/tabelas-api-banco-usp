# API e regras de negócio

Referência da API de cadastros: endpoints, regras e as decisões de interpretação tomadas. A
estrutura das tabelas está nas migrações `V5` e `V6` (`src/main/resources/db/migration`) e desenhada em
[`diagrama-tabelas.html`](diagrama-tabelas.html); o porquê do modelo está em
[`modelo-de-dados.md`](modelo-de-dados.md). Aqui está o que a API faz por cima das tabelas.

## Convenções

- **Só o BFF chama a API:** todo pedido leva o segredo `X-Kawashi-Bff` e o IP do navegador em
  `X-Kawashi-Ip-Cliente`; sem o segredo, `403` a tudo. Ver "Login" abaixo.
- **Login obrigatório:** toda a `/api` exige `Authorization: Bearer <token>`, menos as cerimônias
  (passkey, senha, convite, recuperação) que levam a um token. Sem token, ou com token vencido, revogado ou inválido: `401`, sempre
  com a mesma mensagem. Token na URL é recusado.
- **Caminho base:** `/api`. JSON em UTF-8. Datas em ISO-8601, em UTC e sem fuso (`criadoEm`,
  `atualizadoEm`).
- **Status:** `201` com header `Location` ao criar, `204` ao excluir, `400` para campo inválido,
  `404` para registro que não existe, `409` para duplicidade ou registro com dependentes, `413`
  para corpo grande demais, `422` para regra de negócio violada.
- **Erros** no formato RFC 9457 (`application/problem+json`). Validação de campos devolve a lista
  em `erros`:

  ```json
  {
    "title": "Dados inválidos",
    "status": 400,
    "detail": "Um ou mais campos não passaram na validação.",
    "erros": [{ "campo": "documento", "mensagem": "CPF inválido" }]
  }
  ```

- **Paginação:** `?page=0&size=20&sort=campo,asc` (páginas começam em 0, `size` vai até 100).
  Resposta: `{ "itens": [...], "pagina": 0, "tamanho": 20, "total": 3, "totalPaginas": 1 }`.
  Ordenar por campo que não existe devolve `400`, e `page` grande demais também, em vez de `500`.
  Toda listagem tem desempate por `id`, então a ordem é estável.
- **`PUT` é substituição completa**: o corpo traz todos os campos editáveis. Opcionais omitidos
  viram nulos, e `principal` omitido vale `false`.
- **Normalização na entrada:** todo texto é aparado antes de validar; CNPJ, CPF, CEP e telefone
  aceitam pontuação e são gravados só com dígitos; e-mail em minúscula; UF, tipo e natureza em
  maiúscula; texto opcional em branco vira nulo.

## Caminho de um pedido

Todo pedido a `/api/**` passa pelos filtros nesta ordem (o número é o `@Order`), e cada um pode
recusar antes do seguinte. Depois dos filtros, a regra de acesso da rota (`@Exige`) é conferida pelo
`FiltroDePermissao`. Só chega ao controlador o que passou por todos eles; por último, o serviço confere que
o registro é da empresa da sessão.

| Ordem | Filtro | O que confere | Se não passa |
|---|---|---|---|
| 0 | `CaminhoCanonicoFilter` | caminho sem ponto e vírgula, por cento, barra invertida, barra dupla ou ponto-ponto, e igual ao que o servidor entendeu | `400` |
| 1 | `RegistroDeAcessoFilter` | não recusa: no fim, grava o `LOG_ACESSO` (quem, IP do navegador, método, caminho e status), até das recusas dos filtros seguintes. O `400` da ordem 0 não entra, e o que é recusado antes da ordem 15 leva o IP da conexão | |
| 5 | `CabecalhosDeSegurancaFilter` | veio por HTTPS, quando ele é exigido | `403` |
| 10 | `LimiteDeCorpoFilter` | corpo de até 64 KB | `413` |
| 15 | `FiltroDoBff` | o segredo `X-Kawashi-Bff`, inclusive no login; e o IP do navegador em `X-Kawashi-Ip-Cliente` | `403` sem o segredo; `400` sem o IP |
| 17 | `LimiteDePedidosFilter` | até 600 pedidos por minuto deste IP | `429` com `Retry-After` |
| 20 | `AutenticacaoFilter` | token válido, exceto nas cerimônias de login (passkey, senha, convite, recuperação) | `401`, sempre a mesma resposta |
| 20 | `AutenticacaoFilter` | sessão `CADASTRAR_PASSKEY` ou `CONFIGURAR_2FA` só nas rotas permitidas | `403` |
| depois | `FiltroDePermissao` (fora de `/api/auth`) | a rota tem `@Exige`; termos aceitos; 2FA ativo, se cuida do acesso de outros e entrou com senha; sessão com empresa e perfil com a permissão (nas rotas da plataforma, ser administrador dela); confirmação recente, se a rota dá poder | `403`, dizendo o que falta |
| depois | Controlador | formato dos campos | `400` |
| depois | Serviço | o registro é desta empresa; regras de negócio | `404`; `409` ou `422` |

Passou em tudo: a alteração e a linha do `LOG_ALTERACAO` são gravadas na mesma transação, pela conta de
execução, que só lê e grava linhas. O `401` não diz o motivo: token vencido ou revogado, conta desligada,
vínculo desativado e empresa inativada respondem igual. As mesmas conferências, em forma de perguntas, estão desenhadas em
[Decisão de cada pedido](diagramas.md#9-decisão-de-cada-pedido).
## Endpoints

| Recurso | Endpoints |
|---|---|
| Login (senha e passkey) | sem token: `POST /api/auth/senha/login`, `POST /api/auth/senha/segundo-fator`, `POST /api/auth/senha/esqueci`, `POST /api/auth/senha/redefinir`, `POST /api/auth/passkey/login/opcoes`, `POST /api/auth/passkey/login`, `POST /api/auth/convite/opcoes`, `POST /api/auth/convite`, `POST /api/auth/convite/senha`, `POST /api/auth/recuperacao`. Com token: `GET /api/auth/eu`, `POST /api/auth/senha`, `POST /api/auth/confirmar/senha`, `POST /api/auth/2fa/iniciar`, `POST /api/auth/2fa/ativar`, `POST /api/auth/2fa/desativar`, `POST /api/auth/2fa/perdi`, `PUT /api/auth/identificadores`, `GET /api/auth/dispositivos`, `DELETE /api/auth/dispositivos/{id}`, `GET /api/auth/atividade`, `GET /api/auth/empresas`, `POST /api/auth/empresa`, `GET/POST /api/auth/passkeys`, `POST /api/auth/passkeys/opcoes`, `DELETE /api/auth/passkeys/{id}`, `POST /api/auth/codigos-de-recuperacao`, `POST /api/auth/logout`, `POST /api/auth/sair-de-todos`, `GET /api/auth/termos`, `POST /api/auth/termos/aceite`, `POST /api/auth/confirmar/opcoes`, `POST /api/auth/confirmar`, `GET /api/auth/convites-de-vinculo`, `POST /api/auth/convites-de-vinculo/{id}/aceitar`, `POST /api/auth/convites-de-vinculo/{id}/recusar` |
| Empresa (a da sessão) | `GET /api/empresas` (só a da sessão; filtros `cnpj`, `razaoSocial`, `ativa`), `GET/PUT /api/empresas/{id}` |
| Plataforma | `GET/POST /api/plataforma/empresas`, `POST /api/plataforma/empresas/{id}/inativar`, `.../reativar`, `DELETE /api/plataforma/empresas/{id}` |
| Usuários e perfis (administrador, ou cargo que ele liberou) | `GET/POST /api/usuarios`, `POST/GET /api/usuarios/convites-de-vinculo`, `POST /api/usuarios/convites-de-vinculo/{id}/cancelar`, `PUT /api/usuarios/{id}/perfil`, `POST /api/usuarios/{id}/desativar`, `.../reativar`, `.../convite`, `GET /api/usuarios/historico`, `GET/POST /api/perfis`, `PUT /api/perfis/{id}`, `POST /api/perfis/{id}/desativar`, `.../reativar`, `PUT /api/perfis/{id}/permissoes`, `GET /api/permissoes` |
| Filial | `POST/GET /api/empresas/{empresaId}/filiais`, `GET/PUT/DELETE /api/filiais/{id}`, `POST /api/filiais/{id}/inativar`, `POST /api/filiais/{id}/reativar` |
| Pessoa | `POST/GET /api/empresas/{empresaId}/pessoas` (filtros `tipo`, `ativa`), `GET/PUT/DELETE /api/pessoas/{id}`, `GET /api/pessoas/{id}/documento` (revela o documento inteiro), `POST /api/pessoas/{id}/inativar`, `POST /api/pessoas/{id}/reativar` |
| Contato | `POST/GET /api/filiais/{filialId}/contatos`, `POST/GET /api/pessoas/{pessoaId}/contatos`, `GET/PUT/DELETE /api/contatos/{id}`, `GET /api/contatos/{id}/valor` (revela o valor inteiro) |
| Endereço | `POST/GET /api/filiais/{filialId}/enderecos`, `POST/GET /api/pessoas/{pessoaId}/enderecos`, `GET/PUT/DELETE /api/enderecos/{id}` |

Criar e listar são aninhados no pai (a empresa, ou o dono do contato e do endereço). Operar sobre
um registro específico usa o caminho plano, já que o id basta.

## Regras por tabela

### Empresa
- CNPJ válido (dígitos verificadores), normalizado, único (`409`) e **imutável** (`422` se o `PUT`
  trouxer outro).
- A empresa é sempre a **matriz**: o CNPJ precisa ter ordem `0001` (dígitos 9 a 12), senão `422`
  explicando que filiais se cadastram em `/api/empresas/{id}/filiais`.
- Excluir empresa que tem filiais ou pessoas dá `409` dizendo quantas são. O caminho é inativar.

### Filial
- A empresa precisa existir (`404`) e estar **ativa** (`422`).
- A filial compartilha a **raiz** do CNPJ (8 primeiros dígitos) com a empresa (`422` se for outra),
  e a ordem não pode ser `0001`, que é a matriz (`422`).
- CNPJ único (`409`) e imutável (`422`); só o nome muda.
- Excluir filial que tem contatos ou endereços dá `409`.

### Pessoa
Toda pessoa pertence a uma empresa. O papel dela fica no campo `tipo`, e não em uma tabela por
papel.

- `tipo`: `CLIENTE`, `COLABORADOR`, `SOCIO` ou `FORNECEDOR` (`400` fora da lista).
- `natureza`: `F` (pessoa física) ou `J` (jurídica). O `documento` precisa ser um CPF válido para
  `F` e um CNPJ válido para `J`; o erro sai no campo `documento` (`400`).
- A empresa precisa existir (`404`) e estar **ativa** (`422`).
- O documento é único **por empresa e por tipo** (`409`). A mesma pessoa pode ter dois tipos na
  mesma empresa, ou aparecer em duas empresas: são cadastros separados.
- `tipo`, `natureza` e `documento` são **imutáveis** (`422`). No `PUT`, o documento pode vir
  completo ou como a **máscara** que a API devolveu (vale por "o mesmo"); a máscara de outro documento
  dá `422`. No cadastro, documento mascarado dá `400`.
- O documento sai **mascarado** nas respostas (`***.982.247-**`, `**.222.333/0001-**`), inclusive na
  mensagem de conflito. Inteiro, só em `GET /api/pessoas/{id}/documento`.
- `participacao` (0,01 a 100, até 2 casas) é **obrigatória para sócio** e proibida nos demais
  (`422`). A **soma** das participações dos sócios de uma empresa não passa de 100% (`422`, a
  mensagem diz quanto ainda está disponível). No `PUT` a soma desconta o próprio sócio.
- `cargo` é opcional e só existe para **colaborador** (`422` nos demais).
- Excluir pessoa que tem contatos ou endereços dá `409`.

### Contato e endereço (tabelas auxiliares)
Servem a uma **filial** ou a uma **pessoa**. O dono vem do caminho e nunca muda; a resposta traz
`filialId` ou `pessoaId`, exatamente um preenchido.

- O dono precisa existir (`404`) e estar **ativo** para receber um novo (`422`).
- **Contato:** `tipo` é `EMAIL` ou `TELEFONE`, e o `valor` precisa combinar: um e-mail, ou um
  telefone com DDD de 10 ou 11 dígitos (aceita `(11) 98765-4321`). Erro no campo `valor` (`400`).
  O tipo não muda (`422`). O mesmo valor não se repete no mesmo dono (`409`), e o banco também
  garante isso (índice único sobre a impressão digital).
- O valor do contato sai **mascarado** (`f***@exemplo.com.br`, `(11) *****-4321`); inteiro, só em
  `GET /api/contatos/{id}/valor`. No `PUT`, devolver a máscara mantém o valor (dá para trocar só o
  `principal` sem conhecer o contato); máscara de outro valor dá `400`; no cadastro, valor mascarado
  dá `400`.
- **Endereço:** UF existente (as 27) e CEP com 8 dígitos (aceita `12345-678`).
- **Principal:** o **primeiro** endereço do dono é sempre o principal, mesmo que o pedido diga
  `false`. Para contato a regra vale **por tipo**: um e-mail principal e um telefone principal.
- No máximo **um** principal: marcar outro como principal rebaixa o anterior, na mesma transação.
- Um dono com registros nunca fica sem principal: desmarcar o principal atual dá `422`, e excluí-lo
  enquanto houver outros (do mesmo tipo, no contato) também. Excluir o único é permitido.

## Decisões de interpretação

Todas cobertas por teste.

- **"Pai ativo" vale só para criar.** Atualizar e excluir continuam permitidos em registro cujo pai
  (ou dono) está inativo; a regra restringe o cadastro novo.
- **Principal e `PUT`.** Como `principal` omitido vale `false`, editar o registro **principal
  atual** exige mandar `principal: true`. Para trocar o principal, marca-se outro.
- **Listar filhos de um pai que não existe** devolve `404`, não lista vazia.
- **Inativar e reativar são idempotentes** (repetir devolve `200` e não gera novo log).
- **Ordem das verificações na criação:** campos (`400`), pai existe (`404`), pai ativo (`422`),
  regras do próprio registro (`422`), duplicidade (`409`) e, para sócio, por último a soma das
  participações (`422`). Um sócio repetido que também estouraria os 100% recebe `409`.
- **Filtro por razão social** é "contém", sem diferenciar maiúscula de minúscula, e trata `%` e
  `_` como texto comum.

## Logs da aplicação

Ficam em outro schema, `KAWASHI_ENV_<AMBIENTE>_LOG`, cujas tabelas são criadas pelo repositório de
regras. Só a conta de execução da API tem acesso a ele, e só `INSERT` e `SELECT`.

- **`LOG_ALTERACAO`**: toda criação, alteração e exclusão de cadastro gera uma linha (tabela, id,
  ação), gravada na **mesma transação** da mudança: mudança desfeita não deixa log, e não existe
  mudança gravada sem log. Pedido recusado não gera linha.
- **`LOG_ACESSO`**: cada chamada a `/api/**` (quem, IP do navegador repassado pelo BFF, método,
  caminho, status). Só o caminho entra, nunca a query string nem o corpo.
- **Encadeamento:** um gatilho do banco numera cada linha de `LOG_ALTERACAO` sem buraco, carimba a
  hora do servidor e grava um hash que inclui o da linha anterior. A API não escolhe nenhum desses
  valores. A view `V_LOG_ALTERACAO_QUEBRAS` devolve as linhas com problema (vazia = corrente
  inteira).
- O campo `USUARIO` dos dois logs é `USUARIO:<id>` do token (vazio no `LOG_ACESSO` de pedido sem token).

O que a API tenta e não consegue (`LogDaAplicacaoTest`): alterar ou apagar linhas de log
(`ORA-41900`, falta o privilégio) e enxergar a tabela de controle da corrente (`ORA-00942`).

**Custo conhecido:** o gatilho trava a linha de controle até o fim da transação de quem insere,
então as gravações de um mesmo ambiente são feitas uma de cada vez. Os serviços registram o log
por último, para a trava durar o mínimo.

## Login

Dois jeitos de entrar: **passkey** (WebAuthn), a forma mais forte, e, desde 25/11/2026, **senha** com
segundo fator opcional (app autenticador). A senha voltou porque, num computador sem Windows Hello e
sem Bluetooth, o Windows só oferecia chave USB para a passkey, e entrar ficava difícil demais. Detalhes
e o porquê de cada escolha em "Login por passkey" e "Login por senha", em
[`modelo-de-dados.md`](modelo-de-dados.md); as rotas da senha estão em "Login por senha", abaixo. Os
números ficam em `PARAMETRO_SEGURANCA` (a API só lê). A verificação criptográfica da passkey é da
biblioteca WebAuthn4J (`login/Passkeys`).

### Quem chama: só o BFF

A API não atende o navegador. Quem chama é o **BFF** (repositório `bff-banco-usp`, o servidor do
site), e todo pedido a `/api/**` precisa de dois cabeçalhos (`FiltroDoBff`):

| Cabeçalho | Sem ele |
|---|---|
| `X-Kawashi-Bff`: o segredo compartilhado (`BFF_SEGREDO`, 32+ caracteres, comparado em tempo constante) | `403` a tudo, inclusive ao login |
| `X-Kawashi-Ip-Cliente`: o IP do navegador | `400`. Com o BFF na frente, o IP da conexão é sempre o dele; sem o IP real, o bloqueio por IP pegaria todo mundo de uma vez. A API só acredita nesse cabeçalho **depois** de conferir o segredo |

O token também só circula entre o BFF e a API: o navegador recebe um cookie de sessão `HttpOnly` e
nunca vê o token (um script malicioso na página não tem o que roubar). Em produção, a API também não
deve ser alcançável pela rede de fora; o segredo é a segunda barreira.

### Cerimônias sem token

As respostas de passkey (`credencial`) são o `PublicKeyCredential.toJSON()` do navegador, como veio.

| Pedido | Resposta |
|---|---|
| `POST /api/auth/passkey/login/opcoes` | `200` `{ "publicKey": {...} }`: desafio novo (uso único, 5 min), `userVerification: required`, sem lista de credenciais (o aparelho mostra as contas que tem) |
| `POST /api/auth/passkey/login` `{ "credencial" }` válida | `200` `{ "token": "kw_...", "tipo": "Bearer", "escopo": "COMPLETO", "expiraEm": "...Z", "expiraAbsolutoEm": "...Z" }` |
| credencial desconhecida, assinatura que não confere, desafio inventado/usado/vencido, outra origem ou outro domínio, aparelho que não verificou a pessoa, usuário desligado | `401`, **a mesma** mensagem. O motivo vai só para `TENTATIVA_LOGIN` |
| contador de assinaturas que volta (aparelho clonado) | `401`, e um `CONTADOR_SUSPEITO` no `LOG_SEGURANCA` |
| `POST /api/auth/convite/opcoes` `{ "convite" }` | `200` com as opções de cadastro (`residentKey: required`, `attestation: none`, ES256 ou RS256). Convite inválido, usado ou vencido: `401` |
| `POST /api/auth/convite` `{ "convite", "nome", "credencial" }` | `200` com o token e `codigosDeRecuperacao` (10, **mostrados uma única vez**). O convite deixa de valer. Se era um convite de recuperação, todas as sessões antigas caem |
| `POST /api/auth/recuperacao` `{ "email", "codigo" }` | `200` com um token de escopo `CADASTRAR_PASSKEY`: só serve para ver e cadastrar passkeys, criar uma senha nova (`POST /api/auth/senha`), desligar o 2FA de quem perdeu o app (`POST /api/auth/2fa/perdi`), `logout` e `eu` (o resto dá `403`). O código deixa de valer e as outras sessões caem. Código aceito com ou sem traços, em qualquer caixa |
| 10 falhas do mesmo IP (ou do mesmo bloco /64 de IPv6) em 10 minutos (em qualquer cerimônia, inclusive a confirmação) | `429` com `Retry-After`: o IP (ou o bloco) fica bloqueado por 1 hora |

O segredo do convite vai no **corpo**, nunca no caminho: o `LOG_ACESSO` grava o caminho.

**Legenda das cores**, a mesma em todos os desenhos do projeto ([explicação completa](diagramas.md#como-ler-os-desenhos)):

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart LR
    P["pessoa"]:::pessoa ~~~ S["parte do<br/>sistema"]:::servico ~~~ D[("dado<br/>guardado")]:::dado ~~~ E["de fora<br/>do sistema"]:::externo ~~~ Q{"pergunta"}:::pergunta ~~~ B["aceito"]:::bom ~~~ M["falta um<br/>passo"]:::meio ~~~ R["recusado"]:::ruim

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

Como o login acontece, do botão "Entrar" ao token. O BFF só repassa: quem decide é a API.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
sequenceDiagram
    autonumber
    box rgb(207, 224, 255)
        participant N as Navegador e aparelho
    end
    box rgb(191, 234, 228)
        participant B as BFF
        participant A as API
    end
    box rgb(221, 208, 251)
        participant D as Oracle
    end

    rect rgb(246, 248, 251)
        Note over N,D: 1. O desafio
        N->>B: POST /bff/auth/login/opcoes
        B->>A: POST /api/auth/passkey/login/opcoes (segredo + IP)
        A->>D: grava um DESAFIO aleatório (uso único, 5 min)
        A-->>N: publicKey com challenge, rpId e userVerification required
        Note over N: O aparelho pede digital, rosto ou PIN e assina o desafio com a chave privada, que nunca sai dele
    end

    rect rgb(246, 248, 251)
        Note over N,D: 2. A conferência
        N->>B: POST /bff/auth/login com a credencial assinada
        B->>A: POST /api/auth/passkey/login
        A->>D: consome o DESAFIO (só uma vez, se não venceu)
        A->>D: busca a PASSKEY pela credencial e lê a chave pública
        Note over A: WebAuthn4J confere assinatura, origem, rpId, verificação da pessoa e contador
    end

    rect rgb(246, 248, 251)
        Note over N,D: 3a. Tudo confere
        A->>D: grava TOKEN (só o SHA-256), TENTATIVA_LOGIN e LOG_SEGURANCA
        A-->>B: 200 com o token kw_ e as validades
        Note over B: descarta a sessão antiga, cria uma nova e guarda o token
        B-->>N: 200 SEM o token + cookie __Host-kw_sessao (HttpOnly)
    end

    rect rgb(246, 248, 251)
        Note over N,D: 3b. Ou algo não confere
        A->>D: grava TENTATIVA_LOGIN com o motivo
        A-->>N: 401, a mesma resposta para qualquer motivo
        Note over A,D: 10 falhas do mesmo IP em 10 minutos bloqueiam o IP por 1 hora (429)
    end
```

### Com token

| Pedido | Resposta |
|---|---|
| `GET /api/auth/eu` | `200` `{ usuarioId, pessoaId, escopo, expiraEm, expiraAbsolutoEm, conta }`; `conta` = `{ temSenha, doisFatores, precisaDe2fa, nomeUsuario, celular, loginPorCelular }`, com o celular mascarado (`+55 •••••••4321`) |
| `GET /api/auth/passkeys` | `200` lista `{ id, nome, criadaEm, ultimoUsoEm, sincronizada }` (horas em UTC com `Z`; nada da chave) |
| `POST /api/auth/passkeys/opcoes` e `POST /api/auth/passkeys` `{ "nome", "credencial" }` | `201` `{ id, nome }`. Aparelho já cadastrado, resposta que não confere ou limite de 10 passkeys: `422` |
| `DELETE /api/auth/passkeys/{id}` | `204`, e as sessões abertas com essa passkey caem. A última passkey só pode ser removida se a conta tem senha (senão `422`: a pessoa ficaria sem como entrar); passkey de outra pessoa: `404` |
| `POST /api/auth/codigos-de-recuperacao` | `200` `{ "codigos": [...] }`: 10 novos; os anteriores deixam de valer |
| `GET /api/auth/atividade` | `200`: os últimos 50 acontecimentos da própria conta `{ evento, metodo, ip, dataHora }`, do `LOG_SEGURANCA` e das tentativas recusadas da `TENTATIVA_LOGIN` (evento `TENTATIVA_RECUSADA`, sem o motivo). É como o dono percebe um acesso que não foi dele |
| `POST /api/auth/logout` | `204`: este token para de valer na hora |
| `POST /api/auth/sair-de-todos` | `204`: todas as sessões do usuário caem |
| quarta sessão do mesmo usuário | a mais antiga cai (dois logins ao mesmo tempo contam um depois do outro: a linha do usuário fica travada até o fim da emissão) |

O token só é aceito em `Authorization: Bearer`; token na URL é recusado. Token ausente, inválido,
vencido ou revogado recebem a mesma resposta `401`. Ele vale 15 minutos, é renovado com o uso, até 8
horas depois do login. Os logs dizem quem fez: `LOG_ACESSO.USUARIO` e `LOG_ALTERACAO.USUARIO` gravam
`USUARIO:<id>`.

### Login por senha

O código está em `login/ServicoDeSenha` (com `Senhas`, `Totp`, `Tentativas` e
`DispositivosConfiaveis`). As colunas e as travas do banco são do repositório de regras
(`20_login_por_senha.sql`).

**Identificador.** O e-mail; ou o nome de usuário, se a pessoa criou um; ou o celular, só se ela ligou
"login pelo celular", que o banco só aceita com o 2FA ativo (`CK_USUARIO_TELEFONE_2FA`). Identificador
só com dígitos é celular (por isso o nome de usuário nunca é só números). O celular é normalizado para
dígitos com o código do país: com 10 ou 11 dígitos, ganha o `55` na frente.

**A senha.** Argon2id (biblioteca Bouncy Castle, `bcprov-jdk18on`), com os parâmetros mínimos da OWASP
(19456 KiB de memória, 2 passadas, 1 fio) e sal aleatório de 16 bytes, no formato PHC
`$argon2id$v=19$m=19456,t=2,p=1$sal$hash`; o banco só aceita esse formato (`CK_USUARIO_SENHA`). Regras
(`422` com a mensagem): pelo menos `SENHA_MIN_CARACTERES` (10) e no máximo 200 caracteres; fora da
lista de senhas mais comuns; não pode ter só 1 ou 2 caracteres diferentes; não pode conter a parte do
e-mail antes do `@` (com 3 ou mais caracteres) nem um pedaço do nome com 3 ou mais letras (sem
diferenciar acento).

**A mesma recusa para tudo.** Conta que não existe, senha errada, conta sem senha e conta bloqueada
recebem o mesmo `401`. Para conta que não existe, a API calcula um Argon2 do mesmo jeito: o tempo da
resposta não revela se a conta existe. O motivo vai para `TENTATIVA_LOGIN`.

**Bloqueio.** O bloqueio por IP é o mesmo das passkeys (`Tentativas`, compartilhado). Além dele, há o
da conta: `CONTA_MAX_FALHAS` (5) senhas ou códigos de 2FA errados em `CONTA_BLOQUEIO_MINUTOS` (15) e a
conta para de aceitar senha. As recusas por causa do próprio bloqueio não contam (senão um atacante a
manteria trancada para sempre), e só contam as falhas depois da última troca de senha. O bloqueio vai
para o `LOG_SEGURANCA` (`CONTA_BLOQUEADA`) e o dono recebe um aviso por e-mail. **Entrar com passkey
não é afetado** pelo bloqueio da conta.

**Segundo fator (2FA).** App autenticador, pelo padrão TOTP (RFC 6238): HMAC-SHA1, passo de 30
segundos, 6 dígitos, aceitando um passo antes e um depois. Opcional, mas fortemente recomendado (o site
mostra um aviso a quem não tem). O mesmo código nunca vale duas vezes: o último passo usado fica em
`TOTP_ULTIMO_PASSO`, gravado por um `UPDATE` condicional. O segredo (20 bytes aleatórios, em base32) é
gravado cifrado (AES-GCM, contexto `USUARIO.TOTP_SEGREDO`, coluna `TOTP_SEGREDO_CIFRADO`, `v1:...`). O
QR code é gerado na própria API (biblioteca ZXing core) e vai como uma matriz de 0 e 1, que o site
desenha em SVG: nenhum serviço de imagem de fora vê o segredo. O relógio é o do banco (UTC), o mesmo
para todas as instâncias da API.

**2FA obrigatório para quem cuida do acesso dos outros.** Quem é ADMINISTRADOR de alguma empresa, tem um
cargo com uma [liberação de gestão de acessos](#quem-cuida-dos-usuários-e-dos-cargos), ou é administrador da
plataforma, e entra **com senha** sem ter o 2FA, recebe uma sessão de escopo `CONFIGURAR_2FA`: só
`/api/auth/2fa/iniciar`, `/2fa/ativar`, `/logout`, `/eu`, `/termos` e `/termos/aceite` respondem; o
resto dá `403` "Ative o 2FA". Ao ativar, a API emite um token `COMPLETO` novo e revoga o anterior
(motivo `TOTP_ATIVADO`). Quem entra com passkey já tem dois fatores, e não é obrigado ao TOTP.

| Pedido | Resposta |
|---|---|
| `POST /api/auth/senha/login` `{ "identificador", "senha" }` | `200` com o token (como o da passkey); ou, se a conta tem 2FA e o computador não é de confiança, `200` `{ "segundoFator": true, "desafio" }`. Recusa: `401`, sempre a mesma |
| `POST /api/auth/senha/segundo-fator` `{ "desafio", "codigo", "confiar", "nomeDoComputador" }` | `200` com o token (e `dispositivo`, o segredo do computador de confiança, se `confiar`). Código errado: `422` com um desafio **novo** (tenta de novo sem redigitar a senha), até os limites da conta e do IP. Desafio inválido ou vencido: `401` |
| `POST /api/auth/senha/esqueci` `{ "identificador" }` | `204`, sempre (exista a conta ou não), e nunca antes de 400 ms: criar o link demora mais que não achar a conta, e a diferença de tempo contaria quem tem conta |
| `POST /api/auth/senha/redefinir` `{ "convite", "senha", "codigo" }` | `204`. Link inválido, usado ou vencido: `401`. Conta com 2FA sem o código, ou com o código errado: `422` `{ "precisaCodigo": true }` |
| `POST /api/auth/convite/senha` `{ "convite", "senha" }` | `200` com o token e os `codigosDeRecuperacao`, como o convite com passkey (vale para convite `CADASTRO` ou `NOVA_PASSKEY`). Quem cuida de acessos e não tem 2FA recebe o escopo `CONFIGURAR_2FA` |
| `POST /api/auth/senha` `{ "atual", "nova" }` | `204`: cria ou troca a senha (ver abaixo). Senha atual errada: `422` |
| `POST /api/auth/confirmar/senha` `{ "senha", "codigo" }` | `204`: a sessão fica confirmada, como na confirmação com passkey. Recusa: `422` |
| `POST /api/auth/2fa/iniciar` | `200` `{ segredo, uri, qr }`: o segredo novo (ainda não vale), o `otpauth://` e a matriz do QR code |
| `POST /api/auth/2fa/ativar` `{ "codigo" }` | `204` (ou `200` com o token novo, para a sessão `CONFIGURAR_2FA`). Código errado: `422` |
| `POST /api/auth/2fa/desativar` `{ "codigo" }` | `204`, com um código atual. Recusado (`422`) para quem cuida de acessos e enquanto o login pelo celular estiver ligado |
| `POST /api/auth/2fa/perdi` | `204`: desliga o 2FA sem o código do app, só na sessão de um código de recuperação (outra sessão: `403`; 2FA já desligado: `422`) |
| `PUT /api/auth/identificadores` `{ "nomeUsuario", "celular", "loginPorCelular" }` | `200` com os identificadores. `null` = não mexe, `""` = tira. Nome de usuário ou celular que já é de outra conta: `409` |
| `GET /api/auth/dispositivos`, `DELETE /api/auth/dispositivos/{id}` | os computadores de confiança `{ id, nome, ip, criadoEm, ultimoUsoEm, expiraEm }`; revogar um: `204` |

**Perdeu o app autenticador.** Desligar o 2FA pede um código do app, e quem o perdeu não tem como dar. A
saída é o código de recuperação: a sessão que ele abre (escopo `CADASTRAR_PASSKEY`) pode chamar
`POST /api/auth/2fa/perdi`. Isso não abre porta nova, porque essa sessão já podia cadastrar uma passkey,
que entra sem o app. Junto caem o login pelo celular (o banco só o aceita com 2FA) e os computadores de
confiança; o dono recebe um aviso por e-mail e o banco grava `TOTP_DESATIVADO` no `LOG_SEGURANCA`. Só
usar o código de recuperação não mexe no 2FA. O administrador também pode, mas no próximo login com
senha a sessão dele só serve para ativar o 2FA de novo.

**Desafio do segundo passo.** É uma linha de `DESAFIO` com a finalidade `SEGUNDO_FATOR`, presa ao
usuário, de uso único e com a validade de `DESAFIO_MINUTOS`. A senha não é guardada entre os dois
passos.

**Confiar neste computador.** No passo do código, a pessoa pode marcar "confiar neste computador por 30
dias". A API gera um segredo `kwd_` + 32 bytes aleatórios e guarda só o SHA-256 em
`_SESSAO.DISPOSITIVO_CONFIAVEL`, que vale `DISPOSITIVO_CONFIAVEL_DIAS` (30). O BFF guarda o segredo num
cookie `HttpOnly` e o manda à API no cabeçalho `X-Kawashi-Dispositivo`; ele só dispensa o código do
2FA, e só para a mesma conta (a senha continua sendo pedida). **Vale só na rede em que foi marcado**: o
IP precisa estar no mesmo `/16` (IPv4) ou `/48` (IPv6) de `IP_ORIGEM`; fora dela, a API pede o código,
como a um computador desconhecido. A faixa é larga de propósito: o endereço de casa muda dentro do
mesmo provedor, e não deve incomodar quem é legítimo. Todos os computadores de confiança caem
de uma vez quando a senha é trocada ou redefinida, quando o 2FA é desligado e em "sair de todos os
aparelhos".

**Esqueci minha senha.** Só a conta que **já tem senha** recebe o e-mail: numa conta só com passkey, o
e-mail viraria um jeito de contornar a passkey (para ela, existem os códigos de recuperação). O link é
um convite de finalidade `REDEFINIR_SENHA` (`/redefinir.html#kwc_...`; o que vem depois do `#` não vai
ao servidor), vale `REDEFINICAO_SENHA_MINUTOS` (60), e sai no máximo um por minuto. Com 2FA, redefinir
pede também o código. Redefinir derruba **todas** as sessões (motivo `SENHA_ALTERADA`) e todos os
computadores de confiança. O link de redefinir não serve para cadastrar passkey nem para aceitar
convite: isso contornaria o 2FA.

**Criar ou trocar a senha, logado.** Quem já tem senha informa a atual (errada: `422`, e conta como
falha `CONFIRMACAO`/`SENHA_INVALIDA`); quem só tinha passkey precisa de uma confirmação recente; quem
entrou com código de recuperação (escopo `CADASTRAR_PASSKEY`) define sem nenhuma das duas. A nova
precisa ser diferente da atual. As outras sessões caem (esta continua, menos na recuperação), os
computadores de confiança caem, e o dono recebe um aviso por e-mail.

**Identificadores.** Nome de usuário: minúsculas, de 3 a 30 caracteres entre `a-z`, `0-9`, `.`, `_` e
`-`, não só números, e não pode ser o nome da pessoa (um pedaço do nome, o nome inteiro, primeiro mais
último, pedaços seguidos, também com números em volta); único (`409`). Celular: único (`409`), gravado
cifrado com impressão digital, como os dados pessoais.

**Tokens do login por senha** nascem confirmados (`VERIFICADO_EM` = agora), como os da passkey.

### Criar usuário

Pela API, o administrador da empresa cria o usuário já com o cargo (`POST /api/usuarios`, ver
"Autorização"), e o primeiro administrador nasce com a empresa, pela plataforma. Nos dois casos o
convite vai para o **e-mail da pessoa** (ver "E-mail"): quem pediu vê só para onde foi. O script
`scripts/criar-usuario.ps1` fica para o começo e para emergências: num ambiente novo, cria a primeira
empresa com o administrador dela (`-PrimeiraEmpresa`); depois, cria o usuário com um convite de
uso único (24 h), dá acesso a uma empresa (`-Vincular`) e guarda o link
(`<site>/convite.html#kwc_...`) no Vault, sem mostrar. O segredo vai depois do `#`, que o navegador
nunca manda ao servidor; a página do convite o tira da barra de endereço assim que o lê.

Como uma conta nasce e como volta quem perdeu os aparelhos:

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    subgraph Nasce["Conta nova"]
        ADM["Administrador da empresa<br/>cadastra no site"]:::pessoa --> CRI["API cria USUARIO e<br/>CONVITE (só o hash do<br/>segredo, vale 24 h)"]:::servico
        EMG["Equipe da plataforma,<br/>no começo ou emergência:<br/>criar-usuario.ps1"]:::pessoa --> CRI
        CRI -- "pelo site" --> MAIL["E-mail da pessoa,<br/>com o link"]:::externo
        CRI -- "pelo script" --> VAULT[("Link no Vault, para<br/>entregar por canal<br/>seguro")]:::dado
        MAIL --> CER["Pessoa abre o link e<br/>cria a passkey no aparelho<br/>(ou uma senha)"]:::pessoa
        VAULT --> CER
        CER --> OK["Convite usado; vê uma vez<br/>os 10 códigos de<br/>recuperação e já entra"]:::bom
    end
    subgraph Volta["Perdeu os aparelhos"]
        P{"Tem um código<br/>de recuperação?"}:::pergunta
        P -- sim --> COD["Entra com o código: token<br/>CADASTRAR_PASSKEY, e as<br/>outras sessões caem"]:::meio
        COD --> NOVA["Cadastra uma passkey nova<br/>(ou cria uma senha nova)<br/>e entra com ela"]:::bom
        P -- não --> CONV2["Convite novo (NOVA_PASSKEY),<br/>pelo site ou pelo script:<br/>ao ser usado, todas<br/>as sessões caem"]:::meio
    end
    CONV2 --> CER

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
```

## Autorização

O login diz **quem** é a pessoa; a autorização diz **o que** ela pode fazer e **em quais empresas**.
As tabelas e as travas do banco estão em `14_autorizacao.sql`, no repositório de regras; o porquê, em
"Autorização", em [`modelo-de-dados.md`](modelo-de-dados.md).

### Regras

- **A sessão vive dentro de uma empresa** (`TOKEN.EMPRESA_ID`). Quem tem acesso a uma empresa só já
  entra nela. Quem tem acesso a mais de uma escolhe (`POST /api/auth/empresa`), e trocar emite um
  token novo, revogando o anterior; ele herda o teto de 8 h, que conta do login. Sem empresa escolhida, as rotas de cadastro dão `403` ("Escolha a
  empresa").
- **Uma empresa não enxerga a outra.** Todo registro de outra empresa responde **404**, como se não
  existisse (nem dá para descobrir que existe). A conferência fica no serviço, no método que busca o
  registro, então toda alteração passa por ela. A listagem de empresas mostra só a da sessão.
- **Cada rota tem uma regra** (`@Exige` no controlador), conferida antes do controlador
  (`FiltroDePermissao`). Rota sem regra é **recusada** e o erro vai para o log: esquecer a regra
  fecha a rota, nunca abre. Um teste varre todas as rotas e falha se alguma estiver sem regra.
- **As permissões são lidas do banco a cada pedido.** Trocar o cargo de alguém vale na hora, sem
  esperar a pessoa sair. Tirar o acesso derruba as sessões dela naquela empresa, e o token deixa de
  valer mesmo se o vínculo for desativado por outro caminho (a validação confere o vínculo).
- **Quem manda nos acessos é o ADMINISTRADOR.** Ele pode liberar a um cargo da empresa o cuidado dos
  usuários, o dos cargos, ou os dois; só ele dá ou tira a liberação, e quem a recebe não aumenta o próprio
  poder. As regras estão em [Quem cuida dos usuários e dos cargos](#quem-cuida-dos-usuários-e-dos-cargos).
  O ADMINISTRADOR tem todas as permissões e não se edita.
- **Toda empresa tem sempre pelo menos um administrador ativo.** A troca de cargo ou a desativação que
  deixaria a empresa sem nenhum responde `422`; quem recusa é o banco, com trava por empresa (dois
  administradores se rebaixando ao mesmo tempo passam um de cada vez).
- **O log das trocas** (`LOG_PERMISSAO`): quem trocou, quando, o cargo de quem, de qual perfil para
  qual, e cada permissão posta ou tirada de um perfil. Quem grava é o banco (gatilho), não a API, que
  nem tem `INSERT` nele: o que é feito direto no banco também entra. Perfil, permissão e vínculo não se
  apagam, nem pelo DBA (`ORA-20116`): tirar é desativar, e isso fica no log. É encadeado por hash.
- **Contato e endereço** seguem o dono: os de uma filial usam as permissões de filial, os de uma
  pessoa, as de pessoa. Quem gerencia também lê.
- **Revelar** exige também poder ver o dado mascarado: `DOCUMENTO_REVELAR` com `PESSOA_DOCUMENTO_LER`, e
  `CONTATO_REVELAR` com `PESSOA_CONTATO_LER` (nas filiais, `FILIAL_LER`). Um perfil só com "revelar" não
  percorre os ids lendo documentos.
- **Convite novo de recuperação** (`POST /api/usuarios/{id}/convite`) só para conta que é **só desta
  empresa**: com vínculo ativo aqui, sem vínculo com outra empresa e sem ser administrador da
  plataforma (senão `422`: só a equipe da plataforma resolve). O segredo vai para o e-mail da conta, e
  o administrador vê só para onde foi (antes de 24/11/2026 ele voltava ao administrador, que podia
  entrar como a pessoa). Cada convite novo faz os pendentes do usuário vencerem.
- **Empresa inativada** derruba na hora as sessões presas a ela (`EMPRESA_INATIVADA`), e a validação
  do token confere que a empresa está ativa.
- **Falha fechada fora de um pedido:** sem sessão (uma tarefa agendada, uma thread nova), as
  checagens de empresa e de permissão negam tudo; código interno que precisa passar diz isso
  explicitamente (`Autorizacao.semConferir`).

| Permissão | ADMINISTRADOR | OPERADOR | CONSULTA |
|---|:-:|:-:|:-:|
| `EMPRESA_LER`, `FILIAL_LER`, `PESSOA_LER` | ✓ | ✓ | ✓ |
| `FILIAL_GERENCIAR`, `PESSOA_GERENCIAR` (criar, alterar, inativar, excluir; contatos e endereços) | ✓ | ✓ | |
| `EMPRESA_ALTERAR` (dados da própria empresa) | ✓ | | |
| `TIPO_CLIENTE`, `TIPO_COLABORADOR`, `TIPO_SOCIO`, `TIPO_FORNECEDOR` (quais pessoas) | ✓ | ✓ | ✓ |
| `PESSOA_DOCUMENTO_LER`, `PESSOA_CONTATO_LER`, `PESSOA_ENDERECO_LER`, `PESSOA_FUNCAO_LER` (quais dados) | ✓ | ✓ | ✓ |
| `DOCUMENTO_REVELAR` (CPF/CNPJ inteiro), `CONTATO_REVELAR` (e-mail e telefone inteiros) | ✓ | | |
| `USUARIO_GERENCIAR` (cuidar dos usuários; só o ADMINISTRADOR libera) | ✓ | | |
| `PERFIL_GERENCIAR` (cuidar dos cargos; só o ADMINISTRADOR libera) | ✓ | | |

Esses são os perfis com que toda empresa nasce. O administrador muda o que OPERADOR e CONSULTA
fazem e cria perfis novos. Ele também **renomeia, desativa e
reativa** qualquer perfil, menos o ADMINISTRADOR:

- **Renomear** não tira o cargo de ninguém: o vínculo aponta para o perfil, não para o nome. O nome é único na
  empresa, contando os desativados.
- **Desativar** só o que ninguém ativo usa. Se alguém tem o cargo, a resposta é `422` com a quantidade: dá-se
  outro cargo antes. Nem com o cargo sendo dado no mesmo instante os dois passam: o banco trava o perfil.
- **Desativado**, ninguém o recebe: nem usuário novo, nem troca de cargo, nem quem aceita um convite antigo, nem
  quem volta a ter acesso (`422`: escolha outro cargo ou reative este).
- Tudo fica no `LOG_PERMISSAO`: `PERFIL_RENOMEADO` (de, para), `PERFIL_DESCRICAO_ALTERADA`, `PERFIL_DESATIVADO`
  e `PERFIL_REATIVADO`.

### Quem cuida dos usuários e dos cargos

O dono da empresa pode querer que o sócio também cuide disso. Ele cria o cargo (SOCIO, por exemplo) e marca uma
das duas liberações, ou as duas:

| Liberação | O que abre |
|---|---|
| `USUARIO_GERENCIAR` | criar usuário e convidar (já com o primeiro cargo), cancelar convite, mandar convite novo, tirar e devolver o acesso |
| `PERFIL_GERENCIAR` | criar, editar, renomear e desativar cargos, e trocar o cargo de quem já tem acesso |

Quem recebe a liberação **não vira administrador**. Uma regra só resolve todos os casos, a do **alcance**: ele
só mexe em cargo que não é o ADMINISTRADOR, não tem nenhuma liberação e não pode nada que o dele não possa.
Daí sai que:

- **ninguém muda o próprio cargo**, nem para menos: ele tem a liberação, então está fora do alcance;
- ninguém mexe no ADMINISTRADOR, nem em quem tem a mesma liberação;
- ninguém dá uma permissão que não tem: quem não vê o CPF não cria um cargo que vê;
- **só o ADMINISTRADOR dá ou tira uma liberação**. Tirar vale na hora, com a pessoa logada.

O desenho está em [`diagramas.md`](diagramas.md#quem-mexe-no-cargo-de-quem). Fora do alcance, a API responde `403`
dizendo o porquê (`Autorizacao.cargosAoAlcance`, em `ServicoDeUsuarios`), e as listas trazem `aoAlcance` e
`possoDar` para a tela só oferecer o que dá para fazer. **O banco confere de novo**, sem confiar na API: o autor
que ela informa (`USUARIO:<id>`) tem de ter a liberação naquela empresa (`ORA-20117`) e o cargo tem de estar ao
alcance dele (`ORA-20118`); liberação dada ou tirada por outro que não o ADMINISTRADOR é `ORA-20108`.

- **A liberação não abre dado escondido.** Quem cuida dos usuários vê o nome de todos eles, porque precisa; a
  função no cadastro (`cargo`), só com `PESSOA_FUNCAO_LER`, e não cria acesso para pessoa de um tipo que não vê
  (`404`).
- **2FA:** quem recebe uma liberação passa a precisar do segundo fator, como o administrador.
- **Convite vale enquanto quem convidou puder dar aquele cargo.** Se perdeu a liberação ou saiu da empresa, o
  aceite responde `409` e pede um convite novo.
- **Convite novo de recuperação** para alguém fora do alcance é recusado pela API; esse caso não muda cargo
  nenhum, então o banco não o confere.

### O que cada cargo vê das pessoas

O administrador da empresa decide, cargo por cargo, o que o empregado vê. Exemplo: um cargo "Atendente" com
`PESSOA_LER` e `TIPO_CLIENTE` mostra só o nome dos clientes, sem CPF, contato nem endereço. O desenho está em
[`diagramas.md`](diagramas.md#o-que-cada-cargo-vê-de-uma-pessoa).

| Permissão | O que abre |
|---|---|
| `PESSOA_LER` | nome, tipo, natureza (física ou jurídica) e situação. Nada mais |
| `TIPO_...` | de quais tipos. Sem nenhum, o cargo não vê ninguém. Vale também para gerenciar |
| `PESSOA_DOCUMENTO_LER` | CPF/CNPJ mascarado |
| `PESSOA_CONTATO_LER` | e-mail e telefone mascarados |
| `PESSOA_ENDERECO_LER` | endereços |
| `PESSOA_FUNCAO_LER` | cargo do colaborador e participação do sócio |
| `DOCUMENTO_REVELAR`, `CONTATO_REVELAR` | o valor inteiro, com registro no `LOG_ACESSO` |

- **Quem decide é a API, não a tela** (`VisaoDePessoas`). O dado que o cargo não vê vem `null`, com o nome do
  campo em `ocultos`: `"ocultos": ["documento"]`. Assim a tela distingue "não tem" de "você não vê".
- **Pessoa de tipo fora do alcance** responde `404` e não entra na lista nem no total. Contato e endereço sem
  permissão respondem `403`.
- **Dado escondido não vira pista.** Ordenar por ele dá `400`. Alterar a pessoa mandando o documento, o cargo ou a
  participação que não se vê dá `403`; sem mandar, o que estava fica como estava. Cadastrar sócio exige ver a
  participação, porque a regra dos 100% diria quanto os outros têm.
- **O que ainda se percebe:** quem cadastra pessoas recebe `409` se o documento já existe naquele tipo. É o preço
  de não deixar cadastrar a mesma pessoa duas vezes.
- **Cada empresa tem os seus cargos.** Ela nasce com três (ADMINISTRADOR, OPERADOR e CONSULTA) e cria quantos
  quiser em "Usuários e cargos", cada um com as suas liberações. O "Atendente" da empresa A pode ver o CPF e o da
  B não: são cargos diferentes, e uma empresa não vê nem muda os da outra (`404`). Quem trabalha nas duas tem, em
  cada uma, o cargo de lá.
- **A regra é do cargo, não da pessoa.** Se só um empregado for diferente, crie um cargo para ele.
- **Quem já usava o sistema** não perdeu nada: ao criar as permissões, o banco as deu, uma vez, a todo perfil que
  já via pessoas. O administrador desmarca o que não quiser.

**Dado novo que nem todos podem ver** (um faturamento, por exemplo): siga
[a receita](como-atualizar-diagramas.md#dado-que-nem-todo-cargo-pode-ver).

### Rotas

| Pedido | Quem | Resposta |
|---|---|---|
| `GET /api/auth/empresas` | logado | as empresas em que entra, com o cargo em cada uma |
| `POST /api/auth/empresa` `{ "empresaId" }` | logado | `200` com um token **novo** preso à empresa (o anterior cai). Sem vínculo: `404` |
| `GET /api/auth/eu` | logado | também `empresaId`, `permissoes` (na empresa da sessão), `adminPlataforma`, `termosPendentes` e `exige2fa` (a sessão entrou com senha e ganhou poder sobre os acessos depois: até ativar o 2FA, as rotas de negócio dão `403`) |
| `GET /api/usuarios` | usuários ou cargos | o painel (`V_USUARIO_ACESSOS`): nome, `pessoaId`, cargo, perfil, `aoAlcance`, situação, passkeys, `temSenha`, `doisFatores`, último login |
| `POST /api/usuarios` `{ "pessoaId", "email", "perfilId" }` | usuários, confirmado | `202` `{ enviadoPara }`: o convite foi para o e-mail. A resposta é a MESMA se o e-mail já tem conta (aí nada é criado e o dono do e-mail é avisado). Pessoa ou perfil de outra empresa: `404`; pessoa que já tem usuário: `409` |
| `PUT /api/usuarios/{id}/perfil` `{ "perfilId" }` | cargos, confirmado | `204`. Último administrador: `422` |
| `POST /api/usuarios/{id}/desativar`, `/reativar` | usuários (reativar: confirmado) | `204`; desativar derruba as sessões dele nesta empresa. Último administrador: `422` |
| `POST /api/usuarios/{id}/convite` | usuários, confirmado | `202` `{ enviadoPara }`: convite novo no e-mail da conta, só para quem é só desta empresa (senão `404` ou `422`) |
| `GET /api/usuarios/historico` | usuários ou cargos | o `LOG_PERMISSAO` da empresa (últimas 200 linhas) |
| `GET /api/perfis`, `GET /api/permissoes` | usuários ou cargos | perfis da empresa (também os desativados) com as permissões, `usuariosAtivos` e `aoAlcance` de cada um; a lista de permissões, com `soAdministradorLibera` e `possoDar` |
| `POST /api/perfis` `{ "nome", "descricao", "permissoes" }` | cargos, confirmado | `201`. Nome repetido: `409`; permissão desconhecida: `422`; que quem pede não pode dar: `403` |
| `PUT /api/perfis/{id}` `{ "nome", "descricao" }` | cargos, confirmado | `204`. Nome repetido: `409`; ADMINISTRADOR: `422`; de outra empresa: `404` |
| `POST /api/perfis/{id}/desativar`, `/reativar` | cargos, confirmado | `204`. Em uso ou ADMINISTRADOR: `422`; de outra empresa: `404` |
| `PUT /api/perfis/{id}/permissoes` `{ "permissoes" }` | cargos, confirmado | `204`: o perfil fica com exatamente essas (as que saem são desativadas). ADMINISTRADOR: `422`; permissão que quem pede não pode dar: `403` |
| `POST /api/plataforma/empresas` | administrador da plataforma, confirmado | `201` `{ empresaId, usuarioId, enviadoPara }`: a empresa, os perfis padrão, a pessoa e o usuário do primeiro administrador, o vínculo e o convite, numa transação só. O segredo do convite vai só para o e-mail do administrador novo |
| `GET /api/plataforma/empresas`, `POST .../{id}/inativar`, `.../reativar`, `DELETE .../{id}` | administrador da plataforma (fora o `GET`, confirmado) | todas as empresas; inativar e reativar. Excluir só empresa sem filiais, pessoas e perfis (`409` senão: se inativa) |

Em "Quem", **usuários** é o cargo com `USUARIO_GERENCIAR` e **cargos**, com `PERFIL_GERENCIAR`: o ADMINISTRADOR tem
as duas. Para os outros, cargo ou pessoa fora do alcance responde `403` em todas essas rotas.

O **administrador da plataforma** (tabela `ADMIN_PLATAFORMA`) é a equipe da Kawashi. Ele **não
enxerga** os dados de dentro das empresas: para isso precisaria de um vínculo, como qualquer um. O
papel só se concede pelo banco (`infra/scripts/conceder-admin-plataforma.ps1`, no repositório de
regras), com a conta do engenheiro, e a concessão vai para o `LOG_SEGURANCA`.

Como uma empresa nasce e como alguém ganha um cargo:

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
sequenceDiagram
    autonumber
    box rgb(207, 224, 255)
        participant P as Administrador da plataforma
    end
    box rgb(191, 234, 228)
        participant A as API
    end
    box rgb(221, 208, 251)
        participant D as Oracle
    end
    box rgb(207, 224, 255)
        participant G as Administrador da empresa
    end

    rect rgb(246, 248, 251)
        Note over P,G: 1. Nasce a empresa
        P->>A: POST /api/plataforma/empresas (empresa + primeiro administrador)
        A->>D: EMPRESA, perfis ADMINISTRADOR, OPERADOR, CONSULTA, PESSOA, USUARIO, vínculo, convite
        Note over D: gatilho grava PERFIL_CRIADO e VINCULO_CRIADO no LOG_PERMISSAO
        A-->>P: 201 com "enviado para a***@dominio"
        A--)G: e-mail com o convite (depois do commit)
        Note over P,G: só o administrador novo tem o convite e cria a passkey ou a senha
    end

    rect rgb(246, 248, 251)
        Note over P,G: 2. Ele dá acesso a um funcionário
        G->>A: POST /api/usuarios (pessoa da empresa, perfil OPERADOR)
        A->>D: USUARIO, vínculo com ATUALIZADO_POR = USUARIO:id
        A-->>G: 202 com "enviado para", e o convite vai ao e-mail do funcionário
    end

    rect rgb(246, 248, 251)
        Note over P,G: 3. E troca o cargo dele
        G->>A: PUT /api/usuarios/{id}/perfil (CONSULTA)
        A->>D: UPDATE do vínculo
        Note over D: gatilho grava PERFIL_TROCADO (de OPERADOR para CONSULTA, por USUARIO:id)
        Note over D: trava: a empresa continua com pelo menos um administrador?
        A-->>G: 204 (ou 422 se ficaria sem administrador)
    end
```
## Dados pessoais: cifra e máscara

O documento da pessoa e o valor do contato **nunca chegam ao banco em claro**. A API cifra antes de
gravar (`CifraDeDados`, AES-256-GCM) e guarda ao lado uma impressão digital (HMAC-SHA256 com outra
chave), que é o que o banco usa para a unicidade. As chaves (`CIFRA_CHAVE_DADOS`,
`CIFRA_CHAVE_INDICE`) ficam com a aplicação; sem elas a API não sobe. O detalhe e o porquê estão em
"Criptografia e LGPD", em [`modelo-de-dados.md`](modelo-de-dados.md).

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    IN["CPF, CNPJ, e-mail<br/>ou telefone"]:::externo --> NORM["<b>normaliza</b><br/>só dígitos, minúsculas"]:::servico
    NORM --> CIF["<b>AES-256-GCM</b><br/>CIFRA_CHAVE_DADOS"]:::servico
    NORM --> HM["<b>HMAC-SHA256</b><br/>CIFRA_CHAVE_INDICE"]:::servico
    CIF --> COL1[("coluna _CIFRADO")]:::dado
    HM --> COL2[("coluna _INDICE<br/>unicidade e busca")]:::dado
    COL1 -- "leitura normal" --> MASK["resposta mascarada"]:::bom
    COL1 -- "/documento ou /valor" --> REV["valor inteiro"]:::bom
    REV --> LOGA[("LOG_ACESSO:<br/>quem viu, quando")]:::dado

    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
```

O banco nunca vê o valor em claro; o disco dele ainda é cifrado por baixo (TDE, no repositório de
regras).

| Situação | Resposta |
|---|---|
| Ler pessoa ou contato | valor **mascarado** |
| `GET /api/pessoas/{id}/documento`, `GET /api/contatos/{id}/valor` | valor inteiro; o pedido fica no `LOG_ACESSO` (quem viu o quê e quando) |
| Cifra alterada ou copiada de outra coluna direto no banco | `500`, sem conteúdo na resposta: a cifra autenticada não deixa devolver um valor adulterado |
| Texto em claro gravado direto na coluna cifrada | recusado pelo banco (`CHECK`) |

Revelar exige `DOCUMENTO_REVELAR` ou `CONTATO_REVELAR`, além de poder ver o dado mascarado.

## Contas de banco e transporte

### Duas contas de banco

Quem entra por proxy no schema do ambiente age como o **dono** das tabelas, e o dono sempre pode
apagá-las. Por isso a API usa duas contas, criadas por `create-api-account.ps1 -Papel` no
repositório de regras:

| Conta | Entra em | Quando é usada | O que consegue |
|---|---|---|---|
| **Migração** | `KAWASHI_ENV_<AMBIENTE>` (o dono) | só na subida, pelo Flyway | criar e alterar tabelas |
| **Execução** | `KAWASHI_ENV_<AMBIENTE>_APP` (schema sem objetos) | em todo pedido | ler e gravar linhas, e inserir no log |

Depois de cada migração, o próprio Flyway (`afterMigrate.sql`) concede à conta de execução só
`SELECT`, `INSERT`, `UPDATE` e `DELETE` em cada tabela. Quem invadir a API herda a conta de
execução: não consegue `DROP`, `ALTER`, `TRUNCATE` nem `CREATE` (testado em `ConexaoProxyTest`), não
consegue alterar nem apagar o log, e não lê o histórico das migrações.

O que a separação **não** resolve: a conta de execução ainda lê e altera todas as linhas de
cadastro. Limitar isso por usuário e por empresa é papel do login e da autorização.

### Conexão com o banco cifrada

O servidor Oracle exige cifra AES-256 e conferência SHA-256 em toda conexão pela rede (repositório
de regras, `infra/scripts/apply-network-hardening.ps1`). O driver JDBC negocia sozinho: **nada muda
na configuração da API**. Um cliente que se recuse a cifrar é barrado com `ORA-12660`
(`ConexaoCifradaTest`). Assim, os dados também vão cifrados entre a API e o banco, e não só entre
quem chama e a API (HTTPS).

### Troca da senha do banco sem parar a API

A senha das duas contas é trocada por `infra/scripts/rotate-api-password.ps1` no repositório de
regras, que atualiza o Oracle, o Vault e a linha certa deste `.env`. O Oracle aceita a senha antiga
e a nova juntas por até 1 dia (troca gradual), então a API que está rodando continua conectando
até ser reiniciada com a senha nova.

### HTTPS e cabeçalhos

- **HTTPS obrigatório** com `EXIGIR_HTTPS=true`: pedido a `/api/**` que chegou em HTTP puro recebe
  `403` sem ser processado (e fica registrado no `LOG_ACESSO`). A checagem de saúde continua
  acessível. Fica desligado só no desenvolvimento e nos testes.
- **HTTPS direto na aplicação** com `SSL_ATIVO=true` e um keystore PKCS12; o
  `scripts/gerar-certificado-dev.ps1` gera um autoassinado para desenvolvimento. Atrás de um proxy
  reverso que termina o TLS, vale o cabeçalho `X-Forwarded-Proto`, aceito só de proxies internos.
- **Toda resposta leva**: `Cache-Control: no-store` (a resposta carrega dado pessoal),
  `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` e, em
  HTTPS, `Strict-Transport-Security`.

Verificado ao vivo com o certificado de desenvolvimento: a API respondeu em HTTPS com os cabeçalhos
e recusou HTTP puro na mesma porta. O cabeçalho do proxy reverso **não** foi testado (o MockMvc não
reproduz o comportamento do Tomcat para ele).

## Concorrência

O banco não impede dois "principais" nem soma de participações acima de 100% (são regras entre
linhas), e não sabe que um pai "ativo" pode ser inativado no meio da criação do filho. Por isso as
operações que dependem de uma contagem, de uma soma ou do estado do pai travam a linha do pai até o
fim da transação (`PESSIMISTIC_WRITE`, que no Oracle é `SELECT ... FOR UPDATE`):

| Operação | Linha travada |
|---|---|
| criar filial | empresa |
| criar pessoa; alterar sócio | empresa |
| criar, alterar e excluir contato ou endereço | o dono (filial ou pessoa) |

Leituras não travam. As travas são testadas com concorrência de verdade em `ServidorRealTest`: o
servidor sobe numa porta real e 12 pedidos chegam ao mesmo tempo. Doze sócios de 30% na mesma
empresa resultam em exatamente três gravados (90%) e nove recusados com `422`; doze endereços (ou
contatos) "principais" no mesmo dono deixam um único principal; e doze gravações simultâneas
deixam doze linhas de log em sequência, com a corrente inteira. Tirando as travas de propósito, os
três primeiros testes falham.

A API **não usa coluna de versão** (`@Version`). Dois pedidos simultâneos sobre o mesmo registro
(por exemplo o mesmo `DELETE` enviado duas vezes) se resolvem assim: o segundo não encontra mais a
linha e a API responde `409`, não `500` (`TratadorDeErrosTest`).

`Empresa`, `Filial` e `Pessoa` usam `@DynamicUpdate`: o `UPDATE` grava só as colunas que mudaram.
Sem isso, um `PUT` que muda o nome regravava também `ATIVA` com o valor lido antes e desfazia um
"inativar" que tivesse acontecido no meio.

## Entradas de borda tratadas

- **Texto aparado antes de validar** (`strip()`, que remove também espaços Unicode como U+2003): um
  campo só de espaços é recusado, e 200 letras mais um espaço no fim cabem em 200.
- **Limites em caracteres, não em bytes.** As colunas de texto livre são `VARCHAR2(n CHAR)`: 200
  letras acentuadas cabem numa coluna de 200. Testado com o tamanho máximo em letras acentuadas.
- **Documento só com dígitos e pontuação.** `abc11222333000181xyz` é recusado em vez de ter as
  letras descartadas.
- **Participação com zeros à direita:** `33.330` vale `33.33`; `0.001` é recusado.
- **Maiúscula e minúscula** sempre com `Locale.ROOT`, e o e-mail é normalizado antes de conferir o
  tamanho.
- **Carimbos de tempo em microssegundos**, a precisão da coluna: o `POST` devolve o mesmo valor que
  o `GET` seguinte.
- **Limite de corpo:** mais de 64 KiB (`app.limite-corpo-bytes`) recebe `413`. Vale para o corpo que
  declara o tamanho (recusado sem ser lido) e para o que não declara (transferência fragmentada,
  contado durante a leitura).

## E-mail

O que o sistema manda vai sempre para o e-mail da PRÓPRIA conta (`email/Avisos`), por SMTP (`MAIL_HOST`,
`MAIL_PORT`; no desenvolvimento, o Mailpit do repositório de regras, em http://localhost:8025):

| Mensagem | Quando |
|---|---|
| Convite (primeiro acesso ou acesso novo: "crie uma senha ou cadastre uma passkey") | o administrador cria o usuário ou pede convite novo; a plataforma cria a empresa com o primeiro administrador. Quem pediu vê só `enviadoPara` (`j***@dominio`) |
| Senha nova (link de `/redefinir.html`) | "esqueci minha senha", só para conta que já tem senha |
| Aviso de segurança | passkey cadastrada ou removida, códigos de recuperação novos, código de recuperação usado, acesso recuperado por convite; senha criada, trocada ou redefinida, 2FA ligado ou desligado, identificadores alterados, senha bloqueada por tentativas erradas |
| Convite de vínculo | uma empresa convidou quem já tem conta (ou tentou criar usuário com esse e-mail): a pessoa aceita ou recusa ao entrar |
| "Sem conta" | uma empresa quis dar acesso a um e-mail que não tem conta: o dono do e-mail fica sabendo. A resposta à empresa é a mesma de um envio normal |

- **Só depois do commit:** dentro de uma transação, o envio espera o commit (`CorreioSmtp`); um convite
  desfeito nunca chega a ninguém. Sai em outra thread, por uma fila de até 1000 mensagens: um servidor de
  e-mail lento não segura a resposta. Ao encerrar, a API espera até 10 segundos pela fila. Se o servidor de e-mail falhar, o convite existe, mas não chega: fica
  no log da aplicação (sem endereço nem texto), e o administrador pede outro.
- **E-mail confirmado:** usar um convite que chegou por e-mail grava `USUARIO.EMAIL_CONFIRMADO_EM` (gatilho
  do banco). O convite entregue pela equipe (`criar-usuario.ps1`, Vault) não confirma.
- Cada envio vai para o `LOG_SEGURANCA` (`EMAIL_ENVIADO`, com o tipo; nunca o endereço nem o texto).

## Convite de vínculo: dar acesso a quem já tem conta em outra empresa

As tabelas e as travas são do repositório de regras (`18_convite_de_vinculo.sql`).

| Rota | Quem | Resposta |
|---|---|---|
| `POST /api/usuarios/convites-de-vinculo` `{ "email", "perfilId" }` | quem [cuida dos usuários](#quem-cuida-dos-usuários-e-dos-cargos), confirmado | `202` `{ enviadoPara }`, sempre igual: o e-mail tem conta (cria o convite e avisa), não tem (avisa o dono), já tem acesso ou convite pendente (nada muda) |
| `GET /api/usuarios/convites-de-vinculo` | quem cuida dos usuários | os convites da empresa: usuário, cargo, situação (`PENDENTE`, `ACEITO`, `RECUSADO`, `CANCELADO`, `VENCIDO`), quem convidou, IP, quando, quem respondeu e quando |
| `POST /api/usuarios/convites-de-vinculo/{id}/cancelar` | quem cuida dos usuários | `204`; só pendente desta empresa (senão `404`) e para cargo ao alcance (senão `403`) |
| `GET /api/auth/convites-de-vinculo` | o convidado | os convites pendentes para ele: empresa, cargo, quem convidou (o nome), quando, até quando |
| `POST /api/auth/convites-de-vinculo/{id}/aceitar` | o convidado | `204`: o acesso é criado (ou reativado) com o cargo do convite, em nome de quem convidou, apontando para o convite. Depois é escolher a empresa. Convite de outra pessoa: `404`; respondido, cancelado, vencido, ou de quem não pode mais dar aquele cargo: `409` |
| `POST /api/auth/convites-de-vinculo/{id}/recusar` | o convidado | `204` |

O convite vale 7 dias. Quem convidou, a empresa, o cargo, o IP e a hora não mudam depois (o banco
recusa, ORA-20114, que vira `422`), e o convite e a resposta vão sozinhos para o `LOG_PERMISSAO` e o
`LOG_SEGURANCA`. Criar usuário (`POST /api/usuarios`) com um e-mail que já tem conta também vira um
convite desses.

## Confirmar com a passkey (ou a senha) antes do que é sensível

A sessão guarda a última vez que a pessoa se confirmou (`TOKEN.VERIFICADO_EM`: no login, com passkey ou
senha, ou numa confirmação). Operação sensível exige que seja de menos de `CONFIRMACAO_MINUTOS` (5);
senão, `403` com `{ "title": "Confirme com sua passkey", "confirmar": true }` (o título ficou o mesmo;
o site oferece senha e código, ou passkey).

| Sensível | Onde é conferido |
|---|---|
| cadastrar ou remover passkey, gerar códigos de recuperação | `ServicoDeLogin` (quem entrou com código de recuperação cadastra a passkey nova sem isso: é a própria recuperação) |
| iniciar ou desligar o 2FA, mudar identificadores, criar a primeira senha de quem só tinha passkey | `ServicoDeSenha` (a sessão `CONFIGURAR_2FA` ativa o 2FA sem isso; trocar a senha pede a atual no lugar) |
| criar usuário, trocar cargo, reativar acesso, convite novo, criar, renomear, desativar e reativar perfil, mudar permissões de perfil | `@Exige(..., confirmar = true)` no `FiltroDePermissao` |
| criar, inativar, reativar e excluir empresa (plataforma) | idem |

| Rota | Resposta |
|---|---|
| `POST /api/auth/confirmar/opcoes` | `200` com o desafio (`CONFIRMACAO`, preso a quem está logado) e só as passkeys dele em `allowCredentials`, com verificação obrigatória |
| `POST /api/auth/confirmar` `{ "credencial" }` | `204`: a sessão fica confirmada. Passkey de outra conta, desafio errado ou assinatura que não confere: `422` (e **não** `401`: a sessão continua); conta como falha do IP, como um login |
| `POST /api/auth/confirmar/senha` `{ "senha", "codigo" }` | `204`: o mesmo efeito, com a senha (e o código do app autenticador, se a conta tem 2FA). Vai para o `LOG_SEGURANCA` (`SENHA_CONFIRMADA`). Recusa: `422`, e conta como falha da conta e do IP |

Trocar de empresa (token novo) herda a confirmação do token anterior. O site faz tudo sozinho: recebe o
`403`, pede a senha e o código (ou a passkey ao aparelho), confirma e repete o pedido.

## Termos de uso e política de privacidade (LGPD)

As tabelas (`TERMO`, `ACEITE_TERMO`) são do repositório de regras (`15_aceite_de_termos.sql`); a API só
lê os termos e só insere aceites.

| Rota | Resposta |
|---|---|
| `GET /api/auth/termos` | `200` lista das versões vigentes: `{ id, documento, versao, texto, hashTexto, publicadoEm, aceito }` |
| `POST /api/auth/termos/aceite` `{ "termos": [ids] }` | `200` `{ termosPendentes }`; id que não é de versão vigente: `422`, nada gravado |
| qualquer rota de negócio, com termo pendente | `403` "Aceite os termos" (inclusive as da plataforma) |

`GET /api/auth/eu` traz `termosPendentes`. O aceite repetido não duplica (vale o primeiro). Publicada
uma versão nova (pelo DBA), todo mundo volta a ter pendência.

## Limite de pedidos

`LimiteDePedidosFilter`: mais de `app.limite-pedidos.por-minuto` (padrão 600, `LIMITE_PEDIDOS_POR_MINUTO`)
pedidos do mesmo IP de navegador num minuto recebem `429` com `Retry-After`. É a segunda barreira: o BFF
tem limite próprio, mais baixo nas cerimônias de login. O contador fica em memória (com várias
instâncias, cada uma conta o seu).

## Segredos pelo Vault

`compartilhado/SegredosDoVault` roda na subida, antes de qualquer bean. Com `VAULT_ADDR`,
`VAULT_ROLE_ID` e `VAULT_SECRET_ID` (papel criado por `criar-approle.ps1` no repositório de regras),
entra no Vault e lê `cifra/<AMB>`, `bff/<AMB>` e a senha das duas contas (`api/<conta>`), que passam a
valer mais que o `.env`; revoga o próprio token no fim. Qualquer falha impede a subida. Sem nenhum dos
três, nada muda (segredos do `.env`); com só parte deles, não sobe. Vault em `http` só no próprio
computador.

## Limitações conhecidas

- **Um celular ou nome de usuário que já é de outra conta responde `409`**: quem está logado consegue
  descobrir que aquele celular tem conta aqui (não de quem é).
- **`TENTATIVA_LOGIN` e `LOG_ACESSO` não são encadeados por hash.** A API não os altera, mas quem é DBA
  conseguiria sem deixar marca. Os três logs que decidem uma auditoria (alteração, segurança e
  permissão) são.
- **`@Size` conta unidades UTF-16**, não pontos de código: um emoji vale 2. É o lado seguro.
- **Perdeu o app autenticador, os códigos de recuperação e a passkey:** o administrador da empresa (ou a
  equipe da plataforma) manda um convite novo; aceito com senha, ele abre uma sessão e entrega códigos
  novos, e um deles serve para desligar o 2FA (ver "Perdeu o app autenticador").
- **O log de alteração não guarda o valor antigo nem o novo**, só que o registro mudou. Guardar os
  valores levaria dado pessoal (CPF, nome) para o log.
- **Os testes que gravam de verdade deixam linhas de log** no ambiente de teste, porque a API não
  tem como apagá-las.
