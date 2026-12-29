# Diagramas do sistema

O sistema inteiro em desenhos, do mais geral ao mais detalhado. Cada um responde a **uma** pergunta e
aponta para onde o assunto está explicado. As tabelas, campo a campo, estão em
[`diagrama-tabelas.html`](diagrama-tabelas.html) (abra no navegador).

| # | Diagrama | Pergunta que responde |
|---|---|---|
| 1 | [Contexto](#1-contexto) | Quem usa o sistema e com o que ele conversa? |
| 2 | [Contêineres e zonas de confiança](#2-contêineres-e-zonas-de-confiança) | O que roda onde, e quem consegue alcançar quem? |
| 3 | [Módulos da API](#3-módulos-da-api) | Como o código está dividido? |
| 4 | [Identidade e autorização](#4-identidade-e-autorização-entidades) | Como uma pessoa tem papéis diferentes em empresas diferentes? |
| 5 | [Cadastros](#5-cadastros-entidades) | Como os dados de negócio se ligam à empresa? |
| 6 | [Decisão do login por risco](#6-decisão-do-login-por-risco) | Quando o código do app é pedido, e quando o acesso é barrado? |
| 7 | [Login com senha, código e confiança](#7-login-com-senha-código-e-confiança-no-computador) | O que cada camada faz, e onde ficam os segredos? |
| 8 | [Vida de uma sessão](#8-vida-de-uma-sessão) | Em que estados um token pode estar, e o que o derruba? |
| 9 | [Decisão de cada pedido](#9-decisão-de-cada-pedido) | O que é conferido antes de responder? |
| 10 | [Uma identidade, várias empresas](#10-uma-identidade-várias-empresas) | Como alguém ganha acesso a outra empresa e troca entre elas? |
| 11 | [Trilha de auditoria](#11-trilha-de-auditoria) | Quem grava cada log, e como se percebe uma adulteração? |
| 12 | [Defesa em camadas](#12-defesa-em-camadas) | Se uma camada cair, o que ainda segura? |

O caminho de um pedido filtro a filtro está em [`api-e-regras.md`](api-e-regras.md#caminho-de-um-pedido)
(API) e no [README do BFF](https://github.com/caioteixeir4/bff-banco-usp#como-um-pedido-passa-pelo-bff). O banco por
dentro está em
[`arquitetura.md`](https://github.com/caioteixeir4/regras-banco-usp/blob/master/infra/docs/arquitetura.md).

## 1. Contexto

```mermaid
flowchart TB
    PL["<b>Administrador da plataforma</b><br/>cria e inativa empresas;<br/>não vê os dados delas"]
    AD["<b>Administrador da empresa</b><br/>dá acesso e cargos,<br/>gerencia os cadastros"]
    US["<b>Usuário da empresa</b><br/>operador, consulta<br/>ou cargo próprio"]
    EN["<b>Equipe do banco</b><br/>engenheiro, desenvolvimento,<br/>infraestrutura"]

    SIS(["<b>Sistema Kawashi</b><br/>cadastro de várias empresas numa única instalação,<br/>com uma identidade por pessoa"])

    AP["App autenticador<br/>(código de 6 dígitos)"]
    PK["Aparelho com passkey<br/>(digital, rosto ou PIN)"]
    EM["Servidor de e-mail<br/>(convites e avisos)"]

    PL --> SIS
    AD --> SIS
    US --> SIS
    EN -- "direto no banco, com conta própria,<br/>sem ver linha de negócio (Infra)" --> SIS
    US -.- AP
    US -.- PK
    SIS -- "SMTP" --> EM
```

## 2. Contêineres e zonas de confiança

Só o BFF é publicado para o navegador. Cada seta diz o que é preciso apresentar para passar.

```mermaid
flowchart TB
    NAV["Navegador"]

    subgraph Z1["Zona pública: 127.0.0.1:9090"]
        BFF["<b>kawashi-bff</b><br/>Java 24, Spring Boot<br/>páginas, sessão em memória, guarda o token"]
    end

    subgraph Z2["Rede interna do Docker (kawashi-net): sem porta publicada"]
        API["<b>kawashi-api</b><br/>Java 24, Spring Boot<br/>regras de negócio, login, cifra"]
    end

    subgraph Z3["Dados: portas só em 127.0.0.1"]
        ORA[("<b>kawashi-oracle</b><br/>Oracle 23ai<br/>volumes: dados e carteira do TDE")]
        VAU[("<b>kawashi-vault</b><br/>segredos e âncora do log")]
        MAI["<b>kawashi-mailpit</b><br/>caixa de e-mail de teste"]
    end

    NAV -- "cookie __Host- HttpOnly<br/>+ cabeçalho contra CSRF" --> BFF
    BFF -- "segredo do BFF + token kw_<br/>+ IP do navegador" --> API
    API -- "conta de <b>execução</b> por proxy:<br/>só lê e grava linhas (AES-256 na rede)" --> ORA
    API -. "conta de <b>migração</b>:<br/>só na subida (Flyway)" .-> ORA
    API -. "opcional: AppRole<br/>de uso único na subida" .-> VAU
    API -- "SMTP" --> MAI
    NAV -. "não alcança" .-x API
```

## 3. Módulos da API

As setas são dependências. O login não conhece os cadastros, e os cadastros só conhecem da
autorização o que precisam para perguntar "pode?".

```mermaid
flowchart TB
    subgraph Borda["Borda: filtros, na ordem"]
        direction LR
        F1["Caminho<br/>canônico"] --> F2["Registro<br/>de acesso"] --> F3["HTTPS e<br/>cabeçalhos"] --> F4["Tamanho<br/>do corpo"] --> F5["Segredo<br/>do BFF"] --> F6["Limite de<br/>pedidos"] --> F7["Token"] --> F8["Permissão<br/>da rota"]
    end
    subgraph Identidade["login: quem é"]
        L1["ServicoDeSenha<br/>Senhas (Argon2id), Totp"]
        L2["ServicoDeLogin<br/>Passkeys, Desafios"]
        L3["Tokens<br/>DispositivosConfiaveis"]
        L4["Convites, Codigos<br/>Tentativas, Termos"]
    end
    subgraph Autorizacao["autorizacao: o que pode, e onde"]
        A1["FiltroDePermissao<br/>@Exige"]
        A2["Autorizacao<br/>ServicoDeUsuarios"]
        A3["ConvitesDeVinculo<br/>ServicoDePlataforma"]
    end
    subgraph Negocio["cadastros: as regras de negócio"]
        N1["empresa, filial"]
        N2["pessoa"]
        N3["contato, endereco<br/>(auxiliar: Donos)"]
    end
    subgraph Apoio["apoio"]
        P1["compartilhado.cifra<br/>AES-256-GCM + HMAC"]
        P2["log<br/>alterações e acessos"]
        P3["email<br/>envio em segundo plano"]
    end
    Borda --> Identidade
    Borda --> Negocio
    Borda --> Autorizacao
    Negocio --> Autorizacao
    Autorizacao --> Identidade
    Negocio --> P1
    Negocio --> P2
    Identidade --> P1
    Identidade --> P3
    Autorizacao --> P3
```

## 4. Identidade e autorização (entidades)

A chave do modelo multiempresa é o `USUARIO_EMPRESA`: o papel não é da pessoa, é **do vínculo dela com
cada empresa**. Só os campos que explicam a ideia; todos eles estão no
[diagrama das tabelas](diagrama-tabelas.html).

```mermaid
erDiagram
    PESSOA ||--o| USUARIO : "pode ter uma conta"
    USUARIO ||--o{ USUARIO_EMPRESA : "trabalha em"
    EMPRESA ||--o{ USUARIO_EMPRESA : "dá acesso a"
    PERFIL ||--o{ USUARIO_EMPRESA : "é o cargo no vínculo"
    EMPRESA ||--o{ PERFIL : "define os seus"
    PERFIL ||--o{ PERFIL_PERMISSAO : "reúne"
    PERMISSAO ||--o{ PERFIL_PERMISSAO : "entra em"
    USUARIO ||--o{ CONVITE_VINCULO : "é convidado por"
    PERFIL ||--o{ CONVITE_VINCULO : "é o cargo oferecido"
    CONVITE_VINCULO |o--o| USUARIO_EMPRESA : "aceito, vira"
    USUARIO ||--o| ADMIN_PLATAFORMA : "pode ser"
    USUARIO ||--o{ PASSKEY : "entra com"
    USUARIO ||--o{ TOKEN : "abre sessões"
    EMPRESA |o--o{ TOKEN : "prende a sessão"
    USUARIO ||--o{ DISPOSITIVO_CONFIAVEL : "confia em"

    USUARIO {
        number PESSOA_ID UK
        varchar EMAIL_CIFRADO "AES-GCM"
        varchar EMAIL_INDICE UK "HMAC, para buscar"
        varchar SENHA_HASH "Argon2id ou nulo"
        varchar TOTP_SEGREDO_CIFRADO "AES-GCM ou nulo"
        boolean ATIVO
    }
    USUARIO_EMPRESA {
        number USUARIO_ID FK
        number EMPRESA_ID FK
        number PERFIL_ID FK "da mesma empresa"
        boolean ATIVO
        varchar ATUALIZADO_POR "quem deu o acesso"
    }
    PERFIL {
        number EMPRESA_ID FK
        varchar NOME
        boolean FIXO "ADMINISTRADOR não se edita"
    }
    PERMISSAO {
        varchar CODIGO UK
        boolean EXCLUSIVA_ADMIN "só no ADMINISTRADOR"
    }
    TOKEN {
        varchar TOKEN_HASH UK "SHA-256, nunca o token"
        varchar ESCOPO
        number EMPRESA_ID FK
        timestamp EXPIRA_EM "15 min, renovada no uso"
        timestamp EXPIRA_ABSOLUTO_EM "teto de 8 h"
        timestamp VERIFICADO_EM "última confirmação"
    }
    DISPOSITIVO_CONFIAVEL {
        varchar TOKEN_HASH UK "SHA-256"
        varchar IP_ORIGEM "a rede em que vale"
        timestamp EXPIRA_EM "30 dias"
    }
```

## 5. Cadastros (entidades)

Tudo desce de `EMPRESA`: é por esse caminho que o serviço confere de quem é cada registro.

```mermaid
erDiagram
    EMPRESA ||--o{ FILIAL : "tem"
    EMPRESA ||--o{ PESSOA : "cadastra"
    FILIAL |o--o{ CONTATO : "é dona de"
    PESSOA |o--o{ CONTATO : "é dona de"
    FILIAL |o--o{ ENDERECO : "é dona de"
    PESSOA |o--o{ ENDERECO : "é dona de"

    EMPRESA {
        varchar CNPJ UK "sempre matriz, 0001"
        varchar RAZAO_SOCIAL
        boolean ATIVA
    }
    FILIAL {
        number EMPRESA_ID FK
        varchar CNPJ UK "mesma raiz da empresa"
        boolean ATIVA
    }
    PESSOA {
        number EMPRESA_ID FK
        varchar TIPO "cliente, colaborador, sócio, fornecedor"
        varchar DOCUMENTO_CIFRADO "AES-GCM"
        varchar DOCUMENTO_INDICE "único por empresa e tipo"
        number PARTICIPACAO "só sócio; soma até 100"
    }
    CONTATO {
        number FILIAL_ID FK "um dos dois donos"
        number PESSOA_ID FK "um dos dois donos"
        varchar VALOR_CIFRADO "AES-GCM"
        varchar VALOR_INDICE "não repete no mesmo dono"
    }
    ENDERECO {
        number FILIAL_ID FK "um dos dois donos"
        number PESSOA_ID FK "um dos dois donos"
        varchar CEP
    }
```

## 6. Decisão do login por risco

É aqui que o segundo fator depende do **grau de confiança do dispositivo e da origem do acesso**. O
desenho mostra a entrada com senha; a passkey já reúne dois fatores (o aparelho e a digital, o rosto
ou o PIN) e não passa pelo código.

```mermaid
flowchart TB
    I(["identificador + senha"]) --> IP{"este IP está bloqueado?<br/>(10 falhas em 10 min)"}
    IP -- sim --> R429["<b>429</b> por 1 hora"]
    IP -- não --> CT{"a conta existe, está ativa<br/>e não está bloqueada?<br/>(5 falhas em 15 min)"}
    CT -- não --> R401
    CT -- sim --> SE{"a senha confere?<br/>(Argon2id)"}
    SE -- não --> R401["<b>401</b>, sempre a mesma resposta<br/>e no mesmo tempo;<br/>o motivo só vai para a trilha"]
    SE -- sim --> T{"a conta tem 2FA?"}

    T -- não --> AD{"tem algum poder de<br/>administrador?"}
    AD -- sim --> CONF["sessão <b>CONFIGURAR_2FA</b>:<br/>só serve para ativar o 2FA"]
    AD -- não --> OK

    T -- sim --> D{"este computador foi<br/>marcado como de confiança<br/>nesta conta, há menos de 30 dias?"}
    D -- não --> COD
    D -- sim --> R{"está na mesma rede<br/>em que foi marcado?<br/>(/16 no IPv4, /48 no IPv6)"}
    R -- sim --> OK["sessão <b>COMPLETO</b>"]
    R -- "não: a origem mudou" --> COD["pede o <b>código do app</b><br/>evento AGUARDANDO_2FA na trilha"]
    COD --> C{"código certo e<br/>ainda não usado?"}
    C -- sim --> OK
    C -- não --> F["<b>422</b>; conta como falha<br/>da conta e do IP"]

    classDef bom fill:#e3f4e8,stroke:#1a7f37,color:#12351d
    classDef ruim fill:#fdeceb,stroke:#b42318,color:#4a1410
    classDef meio fill:#fff4dc,stroke:#a86b00,color:#3d2900
    class OK bom
    class R429,R401,F ruim
    class COD,CONF meio
```

## 7. Login com senha, código e confiança no computador

O que importa seguir é **onde cada segredo para**: o token para no BFF, o segredo do computador fica num
cookie que o JavaScript não lê, e o banco só recebe o SHA-256 dos dois.

```mermaid
sequenceDiagram
    autonumber
    participant N as Navegador
    participant B as BFF
    participant A as API
    participant D as Oracle

    N->>B: POST /bff/auth/senha/login (identificador, senha)
    B->>B: confere Origin e X-Kawashi-Csrf, conta o limite do minuto
    B->>A: + segredo do BFF, IP e o cookie do computador, se houver
    A->>D: IP bloqueado? conta bloqueada?
    A->>A: Argon2id (calcula mesmo se a conta não existe)
    A->>D: DESAFIO de uso único + AGUARDANDO_2FA
    A-->>N: 200 { segundoFator, desafio }: ainda sem sessão

    N->>B: POST /bff/auth/senha/segundo-fator (código, "confiar")
    B->>A: repassa
    A->>D: consome o DESAFIO e grava o passo do código (não vale de novo)
    A->>D: TOKEN (só o SHA-256), DISPOSITIVO_CONFIAVEL (só o SHA-256, com a rede)
    A->>D: LOGIN e DISPOSITIVO_CONFIADO no LOG_SEGURANCA
    A-->>B: 200 { token kw_, dispositivo kwd_ }
    B->>B: sessão nova, com identificador novo, guarda o token
    B-->>N: 200 sem token e sem dispositivo
    Note over N,B: dois cookies: __Host-kw_sessao e __Host-kw_dispositivo,<br/>os dois HttpOnly, Secure e SameSite=Strict
```

## 8. Vida de uma sessão

```mermaid
stateDiagram-v2
    direction LR
    [*] --> COMPLETO: passkey, ou senha<br/>(+ código, se preciso)
    [*] --> CONFIGURAR_2FA: administrador com<br/>senha e sem 2FA
    [*] --> CADASTRAR_PASSKEY: código de<br/>recuperação
    CONFIGURAR_2FA --> COMPLETO: ativou o 2FA<br/>(token novo)
    CADASTRAR_PASSKEY --> [*]: criou passkey ou senha<br/>(entra de novo)

    state COMPLETO {
        direction TB
        SemEmpresa: sem empresa escolhida
        NaEmpresa: presa a uma empresa
        Confirmada: confirmada há menos de 5 min
        [*] --> SemEmpresa: acesso a várias
        [*] --> NaEmpresa: acesso a uma só
        SemEmpresa --> NaEmpresa: escolhe (token novo)
        NaEmpresa --> Confirmada: senha + código<br/>ou passkey
    }

    COMPLETO --> VENCIDA: 15 min parada<br/>ou 8 h no total
    COMPLETO --> REVOGADA: ver a lista abaixo
    VENCIDA --> [*]: job do banco apaga
    REVOGADA --> [*]: job do banco apaga
```

Trocar de empresa emite um token novo, preso à outra, e o anterior cai. A confirmação vence sozinha em 5
minutos, e a sessão continua.

O que revoga uma sessão (`TOKEN.MOTIVO_REVOGACAO`): sair; sair de todos os aparelhos; quarta sessão da
mesma pessoa (a mais antiga cai); passkey removida; senha trocada; código de recuperação usado; conta
desligada; acesso à empresa retirado; empresa inativada; troca de empresa; 2FA ativado. Um token
revogado não volta: o gatilho `TOKEN_IMUTAVEL_TRG` recusa até o comando do DBA.

## 9. Decisão de cada pedido

Nenhum pedido é aceito por causa do anterior. O cargo e o vínculo são lidos do banco **a cada pedido**,
por isso trocar o cargo ou retirar o acesso vale na hora.

```mermaid
flowchart TB
    P(["pedido com token"]) --> Q1{"veio do BFF?"}
    Q1 -- não --> X1["403"]
    Q1 -- sim --> Q2{"token existe, não venceu,<br/>não foi revogado?<br/>conta, vínculo e empresa ativos?"}
    Q2 -- não --> X2["401, e a sessão<br/>do navegador cai"]
    Q2 -- sim --> Q3{"a rota declara<br/>a sua regra (@Exige)?"}
    Q3 -- "não: fecha" --> X3["403 + erro no log"]
    Q3 -- sim --> Q4{"aceitou os termos vigentes?<br/>administrador já tem 2FA?"}
    Q4 -- não --> X4["403, dizendo<br/>o que falta"]
    Q4 -- sim --> Q5{"o cargo <b>nesta empresa</b><br/>tem a permissão?"}
    Q5 -- não --> X5["403"]
    Q5 -- sim --> Q6{"é operação sensível?<br/>confirmou há menos de 5 min?"}
    Q6 -- "falta confirmar" --> X6["403 Confirme:<br/>o site pede senha ou passkey"]
    Q6 -- "não é, ou confirmou" --> Q7{"o registro é<br/>desta empresa?"}
    Q7 -- não --> X7["404, como se<br/>não existisse"]
    Q7 -- sim --> OK["executa; alteração e linha do<br/>log na mesma transação"]
    X1 & X2 & X3 & X4 & X5 & X6 & X7 & OK --> L[("LOG_ACESSO: quem, IP, rota, status")]

    classDef bom fill:#e3f4e8,stroke:#1a7f37,color:#12351d
    classDef ruim fill:#fdeceb,stroke:#b42318,color:#4a1410
    class OK bom
    class X1,X2,X3,X4,X5,X6,X7 ruim
```

## 10. Uma identidade, várias empresas

Carla é operadora na empresa A. O administrador da B a convida só para consulta. Ele não descobre se a
conta existe, e nada muda até ela aceitar.

```mermaid
sequenceDiagram
    autonumber
    participant G as Administrador da B
    participant A as API
    participant D as Oracle
    participant C as Carla (operadora na A)

    G->>A: POST /api/usuarios/convites-de-vinculo (e-mail, cargo CONSULTA)
    A->>D: CONVITE_VINCULO pendente, se a conta existe
    A-->>G: 202 "enviado para c***@...", exista a conta ou não
    A--)C: e-mail avisando do convite, sem segredo no link
    C->>A: entra com a conta dela e vê empresa, cargo e quem convidou
    C->>A: aceitar
    A->>D: USUARIO_EMPRESA (Carla, B, CONSULTA)
    D->>D: gatilho: VINCULO_CRIADO no LOG_PERMISSAO, com quem deu

    C->>A: POST /api/auth/empresa (A)
    A->>D: TOKEN novo preso à A, o anterior cai
    C->>A: cadastra uma pessoa na A
    A-->>C: 201 (operadora)
    C->>A: POST /api/auth/empresa (B)
    A->>D: TOKEN novo preso à B, o da A cai
    C->>A: cadastra uma pessoa na B
    A-->>C: 403 (só consulta)
    C->>A: lê uma pessoa da A
    A-->>C: 404 (a sessão está na B)
```

É o cenário C17 e C18 da [avaliação](avaliacao/resultado.md), executado de verdade.

## 11. Trilha de auditoria

```mermaid
flowchart LR
    subgraph Quem["Quem provoca"]
        API["API<br/>(conta de execução)"]
        DBA["Pessoa direto<br/>no banco"]
    end
    subgraph Enc["Encadeados por hash: ORDEM sem buraco, hora do servidor"]
        LA[("<b>LOG_ALTERACAO</b><br/>cadastro criado,<br/>alterado, excluído")]
        LS[("<b>LOG_SEGURANCA</b><br/>login, 2FA, passkey,<br/>convite, bloqueio, termos")]
        LP[("<b>LOG_PERMISSAO</b><br/>cargo e acesso:<br/>de, para, quem")]
    end
    subgraph Sem["Só inserção, sem hash (volume alto)"]
        LC[("<b>LOG_ACESSO</b><br/>todo pedido à API")]
        TL[("<b>TENTATIVA_LOGIN</b><br/>aceitas e recusadas,<br/>com o motivo")]
    end
    subgraph Banco["Trilha do próprio banco"]
        KS[("<b>KAWASHI_SECURITY_LOG</b><br/>logon, DDL, privilégios")]
        UA[("<b>Auditoria unificada</b><br/>do Oracle")]
    end
    API -- "só INSERT" --> LA
    API -- "só INSERT" --> LS
    API -- "só INSERT" --> LC
    API -- "só INSERT" --> TL
    API -- "muda cargo, conta" --> G{{"gatilhos<br/>do banco"}}
    DBA -- "muda cargo, conta" --> G
    G --> LP
    G --> LS
    DBA --> KS
    DBA --> UA
    LA & LS & LP --> V["visões V_..._QUEBRAS:<br/>vazias se a corrente<br/>está inteira"]
    LA & LS & LP -- "todo dia: número e hash<br/>da última linha" --> AN[("<b>âncora no Vault</b>")]
```

Como se percebe uma adulteração:

| O que alguém faria | O que denuncia |
|---|---|
| Mudar o conteúdo de uma linha | o hash dela não bate mais (`V_..._QUEBRAS`) |
| Apagar uma linha do meio | falta um número na `ORDEM`, e o hash seguinte não encaixa |
| Apagar as últimas linhas | `LOG_CADEIA` sabe qual foi a última |
| Recalcular a corrente inteira (exige `DBA`) | a âncora no Vault tem o hash antigo |

`LOG_ACESSO` e `TENTATIVA_LOGIN` não têm hash: a API não consegue alterá-los, mas quem é `DBA`
conseguiria sem deixar marca neles. Está entre os [limites da avaliação](avaliacao.md#limites).

## 12. Defesa em camadas

Cada linha supõe que a camada anterior **já caiu**.

```mermaid
flowchart TB
    subgraph S1["Script malicioso na página (XSS)"]
        direction LR
        a1["CSP: só script<br/>do próprio site"] --> a2["o token não está<br/>no navegador"] --> a3["cookie que o<br/>script não lê"]
    end
    subgraph S2["Senha descoberta"]
        direction LR
        b1["código do app"] --> b2["computador de confiança<br/>só na mesma rede"] --> b3["aviso por e-mail e<br/>atividade da conta"] --> b4["operação sensível<br/>pede confirmação"]
    end
    subgraph S3["Usuário mal-intencionado de outra empresa"]
        direction LR
        c1["sessão presa<br/>a uma empresa"] --> c2["cargo lido a<br/>cada pedido"] --> c3["registro de outra<br/>empresa: 404"]
    end
    subgraph S4["API invadida"]
        direction LR
        d1["conta sem DDL e<br/>sem DELETE no login"] --> d2["log só aceita<br/>inserção"] --> d3["não vira administrador<br/>da plataforma"] --> d4["gatilhos impedem<br/>desrevogar sessão"]
    end
    subgraph S5["Equipe do banco ou cópia do disco"]
        direction LR
        e1["VPD: Infra lê 0 linhas,<br/>até por job"] --> e2["CPF, e-mail e telefone<br/>cifrados pela API"] --> e3["TDE nos arquivos<br/>de dados"] --> e4["âncora do log<br/>fora do banco"]
    end
    S1 ~~~ S2 ~~~ S3 ~~~ S4 ~~~ S5
```

### Ameaças e controles (STRIDE)

| Ameaça | Exemplo neste sistema | Controle principal | Onde é provado |
|---|---|---|---|
| **S**poofing: passar-se por outro | senha vazada; passkey clonada; token inventado | 2FA por risco, contador da passkey, token aleatório de 256 bits guardado como hash | C01 a C10, C12; `SenhaApiTest`, `PasskeyApiTest` |
| **T**ampering: alterar dados | trocar o CPF cifrado de lugar; mexer no log | cifra autenticada com contexto; corrente de hash e âncora | C28; `Test-SchemaLogSomenteInsercao`, `Test-AncoraDoLog` |
| **R**epudiation: negar o que fez | "não fui eu que dei esse cargo" | gatilho grava quem, de, para e quando; `LOG_ACESSO` com a conta e o IP | C21, C24, C26 |
| **I**nformation disclosure: ver o que não deve | empresa A lendo a B; Infra lendo clientes | sessão presa à empresa e 404; máscara e revelação registrada; VPD | C13 a C20; `Test-VpdInfra` |
| **D**enial of service: derrubar | robô testando senhas; corpo gigante | limites por IP no BFF e na API; 64 KB por corpo; a conta bloqueada ainda entra com passkey | C08, C09; `LimiteDePedidosTest` |
| **E**levation of privilege: ganhar poder | consulta se promovendo; empresa sem administrador | permissão exclusiva do administrador; gatilhos no banco; confirmação recente | C22, C23, C25; `Test-Autorizacao` |

Uma negação de serviço em volume, na rede, não é tratada aqui: é papel do proxy ou da nuvem na frente
do BFF.
