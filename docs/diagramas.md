# Diagramas do sistema

O sistema inteiro em desenhos, do mais geral ao mais detalhado. Cada seção responde a **uma** pergunta
e aponta para onde o assunto está explicado. As tabelas, campo a campo, estão em
[`diagrama-tabelas.html`](diagrama-tabelas.html) (abra no navegador).

**Pouco tempo?** Leia o [2](#2-contêineres-e-zonas-de-confiança) (as peças),
o [4](#4-identidade-e-autorização) (a ideia central) e o [6](#6-decisão-do-login-por-risco) (o login por
risco).

| # | Diagrama | Pergunta que responde |
|---|---|---|
| | **O sistema por fora** | |
| 1 | [Contexto](#1-contexto) | Quem usa o sistema e com o que ele conversa? |
| 2 | [Contêineres e zonas de confiança](#2-contêineres-e-zonas-de-confiança) | O que roda onde, e quem consegue alcançar quem? |
| | **Como é feito** | |
| 3 | [Módulos da API](#3-módulos-da-api) | Como o código está dividido? |
| 4 | [Identidade e autorização](#4-identidade-e-autorização) | Como uma pessoa tem papéis diferentes em empresas diferentes? |
| 5 | [Cadastros](#5-cadastros-entidades) | Como os dados de negócio se ligam à empresa? |
| | **Como funciona** | |
| 6 | [Decisão do login por risco](#6-decisão-do-login-por-risco) | Quando o código do app é pedido, e quando o acesso é barrado? |
| 7 | [Login com senha, código e confiança](#7-login-com-senha-código-e-confiança-no-computador) | O que cada camada faz, e onde ficam os segredos? |
| 8 | [Vida de uma sessão](#8-vida-de-uma-sessão) | Em que estados um token pode estar, e o que o derruba? |
| 9 | [Decisão de cada pedido](#9-decisão-de-cada-pedido) | O que é conferido antes de responder? |
| 10 | [Uma identidade, várias empresas](#10-uma-identidade-várias-empresas) | Como alguém ganha acesso a outra empresa e troca entre elas? |
| | **Como se protege** | |
| 11 | [Trilha de auditoria](#11-trilha-de-auditoria) | Quem grava cada log, e como se percebe uma adulteração? |
| 12 | [Defesa em camadas](#12-defesa-em-camadas) | Se uma camada cair, o que ainda segura? |

O caminho de um pedido filtro a filtro está em [`api-e-regras.md`](api-e-regras.md#caminho-de-um-pedido)
(API) e no [README do BFF](https://github.com/caioteixeir4/bff-banco-usp#como-um-pedido-passa-pelo-bff). O banco por
dentro está em
[`arquitetura.md`](https://github.com/caioteixeir4/regras-banco-usp/blob/master/infra/docs/arquitetura.md).

### Como ler os desenhos

Cada cor tem um significado só, e ele não muda de um desenho para outro, nos três repositórios:

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart LR
    P["pessoa"]:::pessoa -- "seta cheia:<br/>o caminho normal" --> S["parte do<br/>sistema"]:::servico
    S -. "pontilhada: só às vezes,<br/>ou por fora" .-> D[("onde o dado<br/>fica guardado")]:::dado
    E["de fora<br/>do sistema"]:::externo ~~~ Q{"pergunta"}:::pergunta ~~~ B["aceito"]:::bom ~~~ M["falta um<br/>passo"]:::meio ~~~ R["recusado"]:::ruim

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

- **Nas conversas** (7 e 10), a coluna tem a cor de quem fala: pessoa, sistema ou dado. As bolinhas numeradas
  dão a ordem, e cada bloco claro é uma etapa.
- **Nas tabelas** (4 e 5), tudo é roxo, porque tudo é dado guardado. Na ponta da linha, dois traços querem
  dizer "um"; bolinha e traço, "zero ou um"; bolinha e pé de galinha, "zero ou vários". `FK` é a chave que
  aponta para outra tabela, e `UK`, um valor que não se repete.

Vai mudar uma tabela ou um fluxo? O passo a passo está em
[`como-atualizar-diagramas.md`](como-atualizar-diagramas.md), e um teste acusa o que ficou para trás.

| Sigla ou nome | O que é aqui |
|---|---|
| **BFF** | o servidor do site: fica entre o navegador e a API e guarda o token |
| **Passkey** | entrar com a digital, o rosto ou o PIN do aparelho, sem senha |
| **2FA** | o segundo fator: o código de 6 dígitos do app autenticador |
| **Vínculo** | a ligação de uma pessoa com uma empresa, com um cargo (`USUARIO_EMPRESA`) |
| **Conta por proxy** | a conta entra no banco com a própria senha e trabalha num schema que não é dela |
| **TDE** | a cifra dos arquivos do banco no disco |
| **VPD** | o filtro do Oracle que esconde linhas conforme quem consulta |

## 1. Contexto

Três tipos de pessoa usam o site, e cada um vê só o que lhe cabe. A equipe do banco não passa pelo
site: entra direto no Oracle, com conta própria e auditada.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    PL["<b>Administrador da plataforma</b><br/>cria e inativa empresas;<br/>não vê os cadastros delas"]:::pessoa
    AD["<b>Administrador da empresa</b><br/>dá acesso e cargos,<br/>gerencia os cadastros"]:::pessoa
    US["<b>Usuário da empresa</b><br/>operador, consulta<br/>ou cargo próprio"]:::pessoa

    SIS(["<b>Sistema Kawashi</b><br/>cadastro de várias empresas numa única<br/>instalação, uma identidade por pessoa"]):::servico

    EN["<b>Equipe do banco</b><br/>engenheiro, desenvolvimento,<br/>infraestrutura"]:::pessoa
    EM["<b>Servidor de e-mail</b><br/>convites e avisos"]:::externo

    PL -- "site" --> SIS
    AD -- "site" --> SIS
    US -- "site" --> SIS
    SIS -- "envia" --> EM
    EN -. "direto no banco" .-> SIS

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
```

Para entrar no site, a pessoa usa a senha (com o código do app autenticador, se tiver 2FA) ou a passkey
do aparelho. Na equipe do banco, quem é da infraestrutura cuida do servidor, e as consultas que faz aos
cadastros voltam vazias.

## 2. Contêineres e zonas de confiança

Só o BFF é publicado para o navegador. Cada seta diz o que é preciso apresentar para passar.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    NAV["Navegador"]:::pessoa

    subgraph Z1["Zona pública: 127.0.0.1:9090"]
        BFF["<b>kawashi-bff</b><br/>páginas e sessão;<br/>guarda o token"]:::servico
    end

    subgraph Z2["Rede interna do Docker: sem porta publicada"]
        API["<b>kawashi-api</b><br/>regras de negócio,<br/>login e cifra"]:::servico
    end

    subgraph Z3["Dados: portas só em 127.0.0.1"]
        VAU[("<b>kawashi-vault</b><br/>segredos e<br/>âncora do log")]:::dado
        ORA[("<b>kawashi-oracle</b><br/>Oracle 23ai, com os<br/>arquivos cifrados")]:::dado
        MAI["<b>kawashi-mailpit</b><br/>e-mail de teste"]:::externo
    end

    NAV -- "cookie que o script não lê<br/>+ cabeçalho contra CSRF" --> BFF
    BFF -- "segredo do BFF + token<br/>+ IP do navegador" --> API
    API -- "conta de <b>execução</b>:<br/>só lê e grava linhas" --> ORA
    API -. "conta de <b>migração</b>:<br/>só na subida" .-> ORA
    API -. "opcional,<br/>só na subida" .-> VAU
    API -- "SMTP" --> MAI

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef externo fill:#dfe5ec,stroke:#5d6b7c,color:#1d2631
```

- **O navegador não alcança a API.** Ela não tem porta publicada e, mesmo de dentro da rede, recusa
  quem não apresenta o segredo do BFF.
- **São duas contas de banco.** A de execução atende os pedidos e não consegue criar nem apagar tabela;
  a de migração, dona das tabelas, só é usada quando a API sobe.
- **O caminho até o Oracle é cifrado** (AES-256), mesmo dentro da máquina.

## 3. Módulos da API

Leia de cima para baixo: o pedido passa pela borda, chega ao cadastro, e o cadastro pergunta "pode?" à
autorização, que pergunta "quem é?" ao login.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    BO["<b>Borda</b><br/>8 filtros, em ordem"]:::servico
    NE["<b>Cadastros</b><br/>as regras de negócio"]:::servico
    AU["<b>Autorização</b><br/>o que pode, e onde"]:::servico
    LO["<b>Login</b><br/>quem é"]:::servico
    TR["<b>Log</b><br/>alterações e acessos"]:::servico
    CI["<b>Cifra</b><br/>dados pessoais"]:::servico
    EM["<b>E-mail</b><br/>convites e avisos"]:::servico

    BO -- "pedido aceito" --> NE
    NE -- "pode?" --> AU
    AU -- "quem é, em qual empresa?" --> LO
    NE --> TR
    NE --> CI
    LO --> CI
    LO --> EM
    AU --> EM

    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
```

| Módulo | Pacote | Principais classes |
|---|---|---|
| Borda | os filtros ficam em `compartilhado`, `log`, `login` e `autorizacao` | caminho canônico → registro de acesso → HTTPS e cabeçalhos → tamanho do corpo → segredo do BFF → limite de pedidos → token → permissão |
| Cadastros | `empresa`, `filial`, `pessoa`, `contato`, `endereco` (e `auxiliar`) | um `...Service` por cadastro; `Donos` diz a quem o contato ou o endereço pertence |
| Autorização | `autorizacao` | `FiltroDePermissao` e `@Exige`, `Autorizacao`, `ServicoDeUsuarios`, `ConvitesDeVinculo`, `ServicoDePlataforma` |
| Login | `login` | `ServicoDeSenha`, `ServicoDeLogin`, `Passkeys`, `Totp`, `Tokens`, `DispositivosConfiaveis`, `Tentativas` |
| Log | `log` | `RegistroDeAlteracoes`, `RegistroDeAcessoFilter` |
| Cifra | `compartilhado.cifra` | AES-256-GCM para guardar, HMAC para buscar |
| E-mail | `email` | `Avisos`, `CorreioSmtp` (envio em segundo plano) |

O login não conhece os cadastros. O desenho deixa de fora dois caminhos de volta: ao criar uma empresa ou
um usuário, a autorização também chama os serviços de `empresa` e `pessoa`; e, para abrir a sessão, o login
pergunta à autorização em quais empresas a pessoa trabalha.

## 4. Identidade e autorização

**É a ideia central do projeto: o cargo não é da pessoa, é do vínculo dela com cada empresa.** Carla tem
uma conta só e dois vínculos:

| Pessoa | Empresa | Cargo | O que acontece |
|---|---|---|---|
| Carla | A | OPERADOR | cadastra e altera |
| Carla | B | CONSULTA | só lê |

Os desenhos trazem só os campos que explicam a ideia; todos eles estão no
[diagrama das tabelas](diagrama-tabelas.html).

### 4.1 O que a pessoa pode, e em qual empresa

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
erDiagram
    USUARIO ||--o{ USUARIO_EMPRESA : "trabalha em"
    EMPRESA ||--o{ USUARIO_EMPRESA : "dá acesso a"
    PERFIL ||--o{ USUARIO_EMPRESA : "é o cargo"
    EMPRESA ||--o{ PERFIL : "define os seus"
    PERFIL ||--o{ PERFIL_PERMISSAO : "reúne"
    PERMISSAO ||--o{ PERFIL_PERMISSAO : "entra em"

    USUARIO_EMPRESA {
        number USUARIO_ID FK
        number EMPRESA_ID FK
        number PERFIL_ID FK "da mesma empresa"
        boolean ATIVO
    }
    PERFIL {
        number EMPRESA_ID FK
        varchar NOME
        boolean FIXO "não se edita"
    }
    PERMISSAO {
        varchar CODIGO UK
        boolean SO_ADMIN_LIBERA
    }

    class USUARIO,USUARIO_EMPRESA,PERFIL,PERFIL_PERMISSAO,PERMISSAO dado
    class EMPRESA dado
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
```

- `PERFIL` é o cargo. Toda empresa nasce com `ADMINISTRADOR` (fixo), `OPERADOR` e `CONSULTA`, e cria,
  renomeia e desativa os seus. Cargo em uso não se desativa.
- `USUARIO_EMPRESA` guarda também quem mexeu por último (`ATUALIZADO_POR`); o histórico inteiro está no
  `LOG_PERMISSAO`.
- Quem já tem conta recebe acesso a outra empresa por um convite (`CONVITE_VINCULO`), que só vira vínculo
  se a pessoa aceitar: ver o [10](#10-uma-identidade-várias-empresas).
- O administrador da plataforma fica numa tabela à parte (`ADMIN_PLATAFORMA`), que a API só lê.

### 4.2 Com o que a pessoa entra

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
erDiagram
    USUARIO ||--o{ PASSKEY : "entra com"
    USUARIO ||--o{ TOKEN : "abre sessões"
    USUARIO ||--o{ DISPOSITIVO_CONFIAVEL : "confia em"

    USUARIO {
        varchar EMAIL_CIFRADO "AES-GCM"
        varchar EMAIL_INDICE UK "HMAC, busca"
        varchar SENHA_HASH "Argon2id"
        varchar TOTP_SEGREDO_CIFRADO "2FA"
    }
    TOKEN {
        varchar TOKEN_HASH UK "SHA-256"
        number EMPRESA_ID FK "empresa atual"
        timestamp EXPIRA_EM "15 min"
        timestamp EXPIRA_ABSOLUTO_EM "8 h"
    }
    DISPOSITIVO_CONFIAVEL {
        varchar TOKEN_HASH UK "SHA-256"
        varchar IP_ORIGEM "origem"
        timestamp EXPIRA_EM "30 dias"
    }

    class USUARIO,PASSKEY dado
    class TOKEN,DISPOSITIVO_CONFIAVEL dado
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
```

Nada do que está aí serve para entrar se o banco vazar: a senha, o token e o segredo do computador são
guardados só como hash, da passkey há só a chave pública, e o segredo do 2FA está cifrado com uma chave
que não fica no banco. Cada `USUARIO` é ligado a uma `PESSOA` do cadastro, mostrada no 5.

## 5. Cadastros (entidades)

Tudo desce de `EMPRESA`: é por esse caminho que o serviço confere de quem é cada registro.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
erDiagram
    EMPRESA ||--o{ FILIAL : "tem"
    EMPRESA ||--o{ PESSOA : "cadastra"
    FILIAL |o--o{ CONTATO : tem
    PESSOA |o--o{ CONTATO : tem
    FILIAL |o--o{ ENDERECO : tem
    PESSOA |o--o{ ENDERECO : tem

    EMPRESA {
        varchar CNPJ UK "matriz"
        varchar RAZAO_SOCIAL
        boolean ATIVA
    }
    FILIAL {
        number EMPRESA_ID FK
        varchar CNPJ UK "raiz da empresa"
        boolean ATIVA
    }
    PESSOA {
        number EMPRESA_ID FK
        varchar TIPO "cliente, sócio..."
        varchar DOCUMENTO_CIFRADO "AES-GCM"
        varchar DOCUMENTO_INDICE "não repete"
        number PARTICIPACAO "só sócio"
    }
    CONTATO {
        number FILIAL_ID FK "ou o outro"
        number PESSOA_ID FK "ou o outro"
        varchar VALOR_CIFRADO "AES-GCM"
        varchar VALOR_INDICE "não repete"
    }
    ENDERECO {
        number FILIAL_ID FK "ou o outro"
        number PESSOA_ID FK "ou o outro"
        varchar CEP
    }

    class EMPRESA,FILIAL,PESSOA,CONTATO,ENDERECO dado
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
```

- O contato e o endereço têm **um** dono: uma filial ou uma pessoa, nunca as duas.
- O tipo da pessoa é cliente, colaborador, sócio ou fornecedor. O documento não se repete na mesma empresa e
  no mesmo tipo.
- A participação dos sócios de uma empresa soma no máximo 100%.

## 6. Decisão do login por risco

É aqui que o segundo fator depende do **grau de confiança do dispositivo e da origem do acesso**. O
desenho mostra a entrada com senha; a passkey já reúne dois fatores (o aparelho e a digital, o rosto
ou o PIN) e não passa pelo código.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    I(["identificador + senha"]):::pessoa --> IP{"este IP está bloqueado?<br/>(10 falhas em 10 min)"}:::pergunta
    IP -- sim --> R429["<b>429</b> por 1 hora"]:::ruim
    IP -- não --> CT{"a conta existe, está ativa<br/>e não está bloqueada?<br/>(5 falhas em 15 min)"}:::pergunta
    CT -- não --> R401["<b>401</b>, sempre a mesma<br/>resposta, no mesmo tempo;<br/>o motivo só vai à trilha"]:::ruim
    CT -- sim --> SE{"a senha confere?<br/>(Argon2id)"}:::pergunta
    SE -- não --> R401
    SE -- sim --> T{"a conta tem 2FA?"}:::pergunta

    T -- não --> AD{"é administrador de<br/>alguma empresa, ou<br/>da plataforma?"}:::pergunta
    AD -- sim --> CONF["sessão <b>CONFIGURAR_2FA</b>:<br/>só serve para ativar o 2FA"]:::meio
    AD -- não --> OK["sessão <b>COMPLETO</b>"]:::bom

    T -- sim --> D{"este computador foi<br/>marcado como de<br/>confiança nesta conta,<br/>há menos de 30 dias?"}:::pergunta
    D -- não --> COD["pede o <b>código do app</b><br/>evento AGUARDANDO_2FA na trilha"]:::meio
    D -- sim --> R{"está na mesma rede<br/>em que foi marcado?<br/>(/16 no IPv4, /48 no IPv6)"}:::pergunta
    R -- sim --> OK
    R -- "não: a origem mudou" --> COD
    COD --> C{"código certo e<br/>ainda não usado?"}:::pergunta
    C -- sim --> OK
    C -- não --> F["<b>422</b> e tenta de novo;<br/>vale como falha da conta<br/>e do IP. No limite: <b>401</b>"]:::ruim

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

## 7. Login com senha, código e confiança no computador

O que importa seguir é **onde cada segredo para**: o token para no BFF, o segredo do computador fica num
cookie que o JavaScript não lê, e o banco só recebe o SHA-256 dos dois.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
sequenceDiagram
    autonumber
    box rgb(207, 224, 255)
        participant N as Navegador
    end
    box rgb(191, 234, 228)
        participant B as BFF
        participant A as API
    end
    box rgb(221, 208, 251)
        participant D as Oracle
    end

    rect rgb(246, 248, 251)
        Note over N,D: 1. A senha
        N->>B: POST /bff/auth/senha/login (identificador, senha)
        Note over B: conta o limite do minuto, confere X-Kawashi-Csrf e Origin
        B->>A: + segredo do BFF, IP e o cookie do computador, se houver
        A->>D: IP bloqueado? conta bloqueada?
        Note over A: Argon2id (calcula mesmo se a conta não existe)
        A->>D: AGUARDANDO_2FA na trilha + DESAFIO de uso único
        A-->>B: 200 { segundoFator, desafio }
        B-->>N: repassa: ainda não há sessão
    end

    rect rgb(246, 248, 251)
        Note over N,D: 2. O código do app
        N->>B: POST /bff/auth/senha/segundo-fator (código, "confiar")
        B->>A: repassa
        A->>D: consome o DESAFIO e grava o passo do código (não vale de novo)
        A->>D: DISPOSITIVO_CONFIAVEL (só o SHA-256 e o IP) e TOKEN (só o SHA-256)
        Note over A,D: no LOG_SEGURANCA: LOGIN (pela API) e DISPOSITIVO_CONFIADO (por gatilho)
        A-->>B: 200 { token kw_, dispositivo kwd_ }
    end

    rect rgb(246, 248, 251)
        Note over N,D: 3. Onde cada segredo para
        Note over B: sessão nova, com identificador novo, guarda o token
        B-->>N: 200 sem token e sem dispositivo no corpo
        Note over N,B: dois cookies: __Host-kw_sessao e __Host-kw_dispositivo, os dois HttpOnly, Secure e SameSite=Strict
    end
```

## 8. Vida de uma sessão

### 8.1 Como nasce e como acaba

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
stateDiagram-v2
    [*] --> CONFIGURAR_2FA: senha, mas cuida de<br/>acessos e não tem 2FA
    [*] --> COMPLETO: passkey, ou senha<br/>(+ código, se preciso)
    [*] --> CADASTRAR_PASSKEY: código de<br/>recuperação
    CONFIGURAR_2FA --> COMPLETO: ativou o 2FA<br/>(token novo)
    COMPLETO --> VENCIDA: 15 min parada<br/>ou 8 h do login
    COMPLETO --> REVOGADA: ver o 8.3
    CADASTRAR_PASSKEY --> REVOGADA: criou passkey ou senha<br/>(o site pede novo login)
    VENCIDA --> [*]
    REVOGADA --> [*]

    class COMPLETO bom
    class CONFIGURAR_2FA,CADASTRAR_PASSKEY meio
    class VENCIDA ruim
    class REVOGADA ruim
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

`CONFIGURAR_2FA` e `CADASTRAR_PASSKEY` são sessões limitadas: só servem para terminar aquele passo, e
vencem nos mesmos prazos da completa. As vencidas e as revogadas são apagadas depois por um job do banco.

O teto de 8 h conta do login. **Trocar de empresa ou ativar o 2FA emite um token novo, mas ele herda o teto**:
nenhuma sessão passa de 8 h sem a pessoa entrar de novo.

### 8.2 Dentro de uma sessão completa

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
stateDiagram-v2
    state "Sem empresa escolhida" as SEM
    state "Na empresa, confirmada" as CONF
    state "Na empresa, sem confirmação recente" as EMP
    [*] --> CONF: entrou, e tem<br/>uma empresa só
    [*] --> SEM: entrou, e tem<br/>várias ou nenhuma
    SEM --> CONF: escolhe nos primeiros<br/>5 min (token novo)
    SEM --> EMP: escolhe<br/>depois disso
    CONF --> EMP: passaram<br/>5 minutos
    EMP --> CONF: senha (+ código, se<br/>tem 2FA) ou passkey

    class SEM meio
    class CONF bom
    class EMP meio
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
```

Operação sensível (dar cargo, criar usuário, cadastrar ou remover passkey, mexer no 2FA) só passa na sessão
confirmada. Trocar a senha pede a senha atual no lugar disso. Quem acaba
de entrar já provou quem é, por isso a sessão nasce confirmada. Trocar de empresa emite um token novo, preso
à outra, e o anterior cai: o novo herda a hora da última confirmação, sem ganhar mais 5 minutos.

### 8.3 O que revoga uma sessão

| Quem provoca | O que aconteceu |
|---|---|
| A própria pessoa, saindo | saiu; saiu de todos os aparelhos; trocou de empresa; abriu a quarta sessão (a mais antiga cai) |
| A própria pessoa, mexendo nas credenciais | trocou ou redefiniu a senha; removeu a passkey daquela sessão; ativou o 2FA que faltava; recuperou o acesso (código ou convite novo) |
| Um administrador | retirou o acesso à empresa; inativou a empresa |

O motivo fica em `TOKEN.MOTIVO_REVOGACAO`. Um token revogado não volta: o gatilho `TOKEN_IMUTAVEL_TRG`
recusa até o comando do DBA. Já a conta desligada no banco (`USUARIO.ATIVO`) nem precisa disso: a sessão não
é revogada, mas para de valer no pedido seguinte, porque a conta é conferida em todos (ver o 9).

## 9. Decisão de cada pedido

Nenhum pedido é aceito por causa do anterior. O cargo e o vínculo são lidos do banco **a cada pedido**,
por isso trocar o cargo ou retirar o acesso vale na hora. Aceito ou recusado, o pedido que chega à API vira
uma linha no `LOG_ACESSO`, com IP, rota, resposta e, se a sessão foi aceita, quem. Ficam de fora o endereço
malformado, barrado com 400 antes de tudo, e o que o BFF recusa sem chamar a API.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    P(["pedido com token"]):::pessoa --> Q1{"veio do BFF?"}:::pergunta
    Q1 -- não --> X1["403"]:::ruim
    Q1 -- sim --> Q2{"o token vale?<br/>conta, vínculo e<br/>empresa ativos?"}:::pergunta
    Q2 -- não --> X2["401, e a sessão<br/>do navegador cai"]:::ruim
    Q2 -- sim --> Q3{"a rota declara<br/>a sua regra (@Exige)?"}:::pergunta
    Q3 -- "não: fecha" --> X3["403 + erro no log"]:::ruim
    Q3 -- sim --> Q4{"aceitou os termos?<br/>quem cuida de acessos e<br/>entrou com senha tem 2FA?"}:::pergunta
    Q4 -- não --> X4["403, dizendo<br/>o que falta"]:::meio
    Q4 -- sim --> Q5{"escolheu a empresa,<br/>e o cargo <b>nela</b><br/>tem a permissão?"}:::pergunta
    Q5 -- não --> X5["403"]:::ruim
    Q5 -- sim --> Q6{"é operação sensível?<br/>confirmou há até 5 min?"}:::pergunta
    Q6 -- "falta confirmar" --> X6["403 com confirmar: true:<br/>o site pede<br/>senha ou passkey"]:::meio
    Q6 -- "não é, ou confirmou" --> Q7{"o registro é desta<br/>empresa, e de um tipo que<br/>o cargo alcança?"}:::pergunta
    Q7 -- não --> X7["404, como se<br/>não existisse"]:::ruim
    Q7 -- sim --> OK["executa: alteração e log<br/>na mesma transação"]:::bom

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef meio fill:#ffd6a3,stroke:#b35c00,color:#402000
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

Quatro casos saem desse caminho:

- **Rotas da própria conta** (`/api/auth/...`: sair, trocar a senha, escolher a empresa) param no segundo
  passo; o que é sensível nelas confere a confirmação no serviço.
- **Sessão limitada** (`CONFIGURAR_2FA`, `CADASTRAR_PASSKEY`): 403 em tudo que não seja terminar aquele passo.
- **Rotas da plataforma** (criar e inativar empresas): em vez do cargo na empresa, exigem que a pessoa esteja
  em `ADMIN_PLATAFORMA`.
- **Contatos e endereços:** a permissão depende de quem é o dono (filial ou pessoa). Por isso a API acha o
  dono primeiro (404, se for de outra empresa ou de um tipo de pessoa que o cargo não alcança) e só depois
  confere o cargo (403).

### O que cada cargo vê de uma pessoa

Carlos é o dono da empresa e João, o empregado. Carlos abre "Usuários e cargos" e marca, no cargo do João, os
tipos de pessoa e os dados que ele precisa ver. "Ver pessoas" sozinho dá só o nome, o tipo e se está ativa; cada
dado a mais é uma permissão.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    J(["<b>João</b> abre<br/>uma pessoa"]):::pessoa --> T{"o cargo alcança<br/>o tipo dela?"}:::pergunta
    T -- não --> X["404, e ela não entra<br/>na lista nem no total"]:::ruim
    T -- sim --> N["nome, tipo e situação"]:::bom
    N --> D{"vê este dado?<br/>documento, contato,<br/>endereço, cargo<br/>ou participação"}:::pergunta
    D -- não --> O["o valor não sai da API:<br/>a tela mostra<br/><b>sem acesso</b>"]:::ruim
    D -- sim --> M["documento e contato<br/>mascarados;<br/>o resto, inteiro"]:::bom
    M --> V{"pediu o valor inteiro<br/>e pode revelar?"}:::pergunta
    V -- não --> F["continua<br/>mascarado"]:::ruim
    V -- sim --> I["valor inteiro"]:::bom
    I --> L[("<b>LOG_ACESSO</b><br/>quem viu, quando")]:::dado

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

O dado escondido também não vira pista: não ordena a lista, e quem altera a pessoa não mexe nele nem consegue
testar se acertou o CPF. As permissões, uma a uma, estão em
[`api-e-regras.md`](api-e-regras.md#o-que-cada-cargo-vê-das-pessoas).

### Quem mexe no cargo de quem

Carlos tem uma sócia, a Ana. Ele cria o cargo SOCIO e marca nele uma das liberações, ou as duas: cuidar dos
**usuários** (criar, convidar, tirar e devolver o acesso) e cuidar dos **cargos** (criar, editar e trocar o cargo
de alguém). A Ana passa a cuidar da equipe, mas não vira administradora:

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    P(["alguém quer mudar<br/>um cargo, ou o cargo<br/>de uma pessoa"]):::pessoa --> A{"é o ADMINISTRADOR<br/>da empresa?"}:::pergunta
    A -- não --> L{"o cargo dele recebeu<br/>a liberação para isso?<br/>usuários ou cargos"}:::pergunta
    L -- não --> X1["403"]:::ruim
    L -- sim --> C{"o cargo a mudar é o<br/>ADMINISTRADOR, ou tem<br/>alguma liberação?"}:::pergunta
    C -- "sim: o próprio<br/>cargo cai aqui" --> X2["403: só o<br/>ADMINISTRADOR<br/>mexe nele"]:::ruim
    C -- não --> M{"esse cargo pode algo que<br/>o de quem pede<br/>não pode?"}:::pergunta
    M -- sim --> X3["403: ninguém dá<br/>o que não tem"]:::ruim
    M -- não --> B{"<b>o banco</b> confere tudo<br/>de novo: passou?"}:::pergunta
    A -- sim --> B
    B -- não --> X4["desfaz tudo<br/>ORA-20108, 20117,<br/>20118 ou 20103"]:::ruim
    B -- sim --> OK["mudou, e vale<br/>na hora"]:::bom
    OK --> LOG[("<b>LOG_PERMISSAO</b><br/>quem, de, para, quando")]:::dado

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

- **Só o ADMINISTRADOR dá ou tira uma liberação.** Nenhum outro cargo consegue, nem quem a recebeu.
- **O último administrador não sai:** mudança que deixaria a empresa sem nenhum é desfeita (`ORA-20103`), até a
  feita por ele mesmo.
- **Por que conferir duas vezes:** se a API errar um dia, a Ana ainda não consegue se promover. O banco refaz a
  conta sozinho, com o usuário que a API informou. O que ele não pega é uma API invadida, que minta sobre quem
  pediu: aí valem as outras camadas ([seção 12](#12-defesa-em-camadas)).

As regras em texto estão em [`api-e-regras.md`](api-e-regras.md#quem-cuida-dos-usuários-e-dos-cargos).

## 10. Uma identidade, várias empresas

Carla é operadora na empresa A. O administrador da B a convida só para consulta. Ele não descobre se a
conta existe, e nada muda até ela aceitar. O BFF, por onde todo pedido passa, ficou fora do desenho.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
sequenceDiagram
    autonumber
    box rgb(207, 224, 255)
        participant G as Administrador da B
    end
    box rgb(191, 234, 228)
        participant A as API
    end
    box rgb(221, 208, 251)
        participant D as Oracle
    end
    box rgb(207, 224, 255)
        participant C as Carla (operadora na A)
    end

    rect rgb(246, 248, 251)
        Note over G,C: 1. O convite
        G->>A: POST /api/usuarios/convites-de-vinculo (e-mail, cargo CONSULTA)
        A->>D: CONVITE_VINCULO pendente, se a conta existe
        A-->>G: 202 "enviado para c***@...", exista a conta ou não
        A--)C: e-mail avisando do convite, sem segredo no link
    end

    rect rgb(246, 248, 251)
        Note over G,C: 2. Carla aceita
        C->>A: entra com a conta dela, na A, e vê o convite: empresa, cargo e quem convidou
        C->>A: POST /api/auth/convites-de-vinculo/{id}/aceitar
        A->>D: USUARIO_EMPRESA (Carla, B, CONSULTA)
        Note over D: gatilho: VINCULO_CRIADO no LOG_PERMISSAO, com quem deu
    end

    rect rgb(246, 248, 251)
        Note over G,C: 3. Na empresa A, ela é operadora
        C->>A: POST /api/empresas/{A}/pessoas
        A-->>C: 201
    end

    rect rgb(246, 248, 251)
        Note over G,C: 4. Na empresa B, só consulta
        C->>A: POST /api/auth/empresa (escolhe a B)
        A->>D: TOKEN novo preso à B, o da A cai
        C->>A: POST /api/empresas/{B}/pessoas
        A-->>C: 403 (o cargo dela na B não permite)
        C->>A: GET /api/pessoas/{id} de alguém da A
        A-->>C: 404 (a sessão está na B)
    end
```

As etapas 3 e 4 são os cenários C17 e C18 da [avaliação](avaliacao/resultado.md), executados de verdade.

## 11. Trilha de auditoria

### 11.1 Quem grava cada log

O que a API faz, ela mesma registra. Já mudança de cargo, de senha, de 2FA e de computador de confiança é
registrada por **gatilho do banco**, para valer também quando alguém mexe direto nele, por fora da API.
Passkeys e códigos de recuperação não têm esse gatilho: só a API os registra.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart LR
    API["<b>API</b><br/>conta de execução"]:::servico
    DBA["<b>Pessoa</b><br/>direto no banco"]:::pessoa
    G{{"gatilhos<br/>do banco"}}:::servico

    LC[("<b>LOG_ACESSO</b><br/>pedidos que chegam à API")]:::dado
    TL[("<b>TENTATIVA_LOGIN</b><br/>aceitas e recusadas")]:::dado
    LA[("<b>LOG_ALTERACAO</b> 🔗<br/>cadastros")]:::dado
    LS[("<b>LOG_SEGURANCA</b> 🔗<br/>login, 2FA, convites")]:::dado
    LP[("<b>LOG_PERMISSAO</b> 🔗<br/>cargos e acessos")]:::dado
    KS[("<b>Trilha do banco</b><br/>logon, DDL, privilégios")]:::dado

    API -- "insere" --> LC
    API -- "insere" --> TL
    API -- "insere" --> LA
    API -- "insere" --> LS
    API -- "muda cargo<br/>ou conta" --> G
    DBA -- "muda cargo<br/>ou conta" --> G
    G --> LS
    G --> LP
    DBA -- "qualquer comando<br/>auditado" --> KS

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
```

🔗 marca os três logs **encadeados por hash**: cada linha tem um número sem buraco, a hora do servidor e
um hash que inclui o da linha anterior. Em nenhum log a API consegue alterar ou apagar uma linha. A
trilha do banco é o `KAWASHI_SECURITY_LOG` e a auditoria unificada do Oracle.

### 11.2 Como uma adulteração aparece

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart LR
    L[("<b>3 logs</b> 🔗<br/>encadeados")]:::dado
    L --> V["<b>visões V_..._QUEBRAS</b><br/>refazem a corrente"]:::servico
    L -- "tarefa diária: número e<br/>hash da última linha" --> A[("<b>âncora</b><br/>no Vault")]:::dado
    V --> Q{"tudo<br/>bate?"}:::pergunta
    A --> Q
    Q -- sim --> OK["corrente<br/>inteira"]:::bom
    Q -- não --> X["adulteração<br/>apontada"]:::ruim

    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
    classDef pergunta fill:#fff6c2,stroke:#a88400,color:#332900
    classDef bom fill:#bdecc9,stroke:#1a7f37,color:#0c2f18
    classDef ruim fill:#ffc9c2,stroke:#b42318,color:#47120d
```

| O que alguém faria | O que denuncia |
|---|---|
| Mudar o conteúdo de uma linha | o hash dela não bate mais (`V_..._QUEBRAS`) |
| Apagar uma linha do meio | falta um número na `ORDEM`, e o hash seguinte não encaixa |
| Apagar as últimas linhas | `LOG_CADEIA` sabe qual foi a última |
| Recalcular a corrente inteira (exige `DBA`) | a âncora no Vault tem o hash antigo, para o que foi escrito até a última âncora |

A âncora é gravada por `ancorar-log.ps1`, que precisa estar agendado no computador. No Vault de
desenvolvimento, que vive em memória, ela se perde quando o contêiner reinicia.

`LOG_ACESSO` e `TENTATIVA_LOGIN` não têm hash: a API não consegue alterá-los, mas quem é `DBA`
conseguiria sem deixar marca neles. Está entre os [limites da avaliação](avaliacao.md#limites).

## 12. Defesa em camadas

Cada quadro é um ataque diferente. Dentro dele, cada caixa supõe que a anterior **já falhou**: é o que
ainda segura.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    subgraph S1["Script malicioso na página (XSS)"]
        direction LR
        a1["CSP: só script<br/>do próprio site"]:::servico --> a2["o token não está<br/>no navegador"]:::servico --> a3["cookie que o<br/>script não lê"]:::servico
    end
    subgraph S2["Senha descoberta"]
        direction LR
        b1["código do app"]:::servico --> b2["computador de confiança<br/>só na mesma rede"]:::servico --> b3["atividade da conta<br/>e aviso de bloqueio"]:::servico --> b4["operação sensível<br/>pede confirmação"]:::servico
    end
    subgraph S3["Usuário mal-intencionado de outra empresa"]
        direction LR
        c1["sessão presa<br/>a uma empresa"]:::servico --> c2["cargo lido a<br/>cada pedido"]:::servico --> c3["registro de outra<br/>empresa: 404"]:::servico
    end
    subgraph S4["API invadida"]
        direction LR
        d1["conta sem DDL e<br/>sem DELETE no login"]:::servico --> d2["log só aceita<br/>inserção"]:::servico --> d3["não vira administrador<br/>da plataforma"]:::servico --> d4["gatilhos impedem<br/>desrevogar sessão"]:::servico
    end
    subgraph S5["Equipe do banco ou cópia do disco"]
        direction LR
        e1["VPD: Infra lê 0 linhas,<br/>até por job"]:::servico --> e2["CPF, e-mail e telefone<br/>cifrados pela API"]:::servico --> e3["TDE nos arquivos<br/>de dados"]:::servico --> e4["âncora do log<br/>fora do banco"]:::servico
    end
    S1 ~~~ S2 ~~~ S3 ~~~ S4 ~~~ S5

    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
```

### Ameaças e controles (STRIDE)

| Ameaça | Exemplo neste sistema | Controle principal | Onde é provado |
|---|---|---|---|
| **S**poofing: passar-se por outro | senha vazada; passkey clonada; token inventado | 2FA por risco, contador da passkey, token aleatório de 256 bits guardado como hash | C01 a C10, C12; `SenhaApiTest`, `PasskeyApiTest` |
| **T**ampering: alterar dados | levar um valor cifrado para outra coluna; mexer no log | cifra autenticada com contexto; corrente de hash e âncora | C28; `Test-SchemaLogSomenteInsercao`, `Test-AncoraDoLog` |
| **R**epudiation: negar o que fez | "não fui eu que dei esse cargo" | gatilho grava quem, de, para e quando; `LOG_ACESSO` com a conta e o IP | C21, C24, C26, C35, C40 |
| **I**nformation disclosure: ver o que não deve | empresa A lendo a B; Infra lendo clientes | sessão presa à empresa e 404; cada cargo vê só os dados que o administrador marcou; máscara e revelação registrada; VPD | C13 a C20, C29 a C33; `VisaoDePessoasApiTest`, `Test-VpdInfra` |
| **D**enial of service: derrubar | robô testando senhas; corpo gigante | limites por IP no BFF e na API; 64 KB por corpo; a conta bloqueada ainda entra com passkey | C08, C09; `LimiteDePedidosTest` |
| **E**levation of privilege: ganhar poder | consulta se promovendo; empresa sem administrador | só o administrador libera a gestão de acessos, e quem a recebe não aumenta o próprio poder; o banco confere o autor de cada mudança; confirmação recente | C22, C23, C25, C34 a C41; `Test-Autorizacao` |

Uma negação de serviço em volume, na rede, não é tratada aqui: é papel do proxy ou da nuvem na frente
do BFF.
