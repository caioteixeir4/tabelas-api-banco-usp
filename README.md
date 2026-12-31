# tabelas-api-banco-usp

Tabelas de negócio e API do banco Oracle da Kawashi Sistemas, em **Java 24 + Spring Boot 4.1**.
Projeto da pós-graduação na USP.

O banco guarda **estrutura** (tipo, tamanho, formato, unicidade, chaves). Toda **regra de
negócio** mora na API. Este repositório roda sobre as regras de segurança do
`regras-banco-usp` (hardening, ambientes, perfis, auditoria, Vault): aquele define quem entra no
banco e como, este define o que existe dentro dos schemas e como se usa. Quem chama esta API é o
`bff-banco-usp`, o servidor do site (ver a seção abaixo).

## Os três repositórios do projeto

O sistema é dividido em três repositórios, um para cada camada. Cada um só precisa conhecer o
vizinho pelo que está descrito aqui; os detalhes ficam no README de cada um.

| Repositório | É responsável por | Não faz |
|---|---|---|
| [`regras-banco-usp`](https://github.com/caioteixeir4/regras-banco-usp) | O **banco Oracle e o Vault**: hardening, ambientes, contas e perfis (RBAC por proxy), auditoria, criptografia em disco (TDE) e na rede, e os schemas que a API não pode controlar (log, login e sessão). Define **quem entra no banco e o que cada conta pode fazer**. | Tabelas de negócio, API, site |
| [`tabelas-api-banco-usp`](https://github.com/caioteixeir4/tabelas-api-banco-usp) | As **tabelas de negócio** (empresa, filial, pessoa, contato, endereço) e a **API REST**: regras de negócio, cifra dos dados pessoais, login (senha com 2FA, ou passkey) e emissão do token. Define **o que existe dentro dos schemas e como se usa**. | Contas do banco, tela; não atende o navegador |
| [`bff-banco-usp`](https://github.com/caioteixeir4/bff-banco-usp) | O **site** e o servidor dele (BFF): as páginas, o cookie de sessão e a guarda do token, que nunca chega ao navegador. Repassa à API só o que o site usa. | Regra de negócio, acesso ao banco |

**Legenda das cores**, a mesma em todos os desenhos do projeto ([explicação completa](docs/diagramas.md#como-ler-os-desenhos)):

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

```mermaid
%%{init: {"theme": "base", "themeVariables": {"primaryColor": "#eef2f7", "primaryBorderColor": "#5d6b7c", "primaryTextColor": "#10161d", "textColor": "#10161d", "titleColor": "#10161d", "tertiaryColor": "#ffffff", "tertiaryTextColor": "#10161d", "lineColor": "#7d8ca0", "edgeLabelBackground": "#eef2f7", "clusterBkg": "#f6f8fb", "clusterBorder": "#9aa8b8", "actorBkg": "#ffffff", "actorBorder": "#5d6b7c", "actorTextColor": "#10161d", "actorLineColor": "#7d8ca0", "signalColor": "#5d6b7c", "signalTextColor": "#10161d", "sequenceNumberColor": "#ffffff", "noteBkgColor": "#dfe5ec", "noteBorderColor": "#5d6b7c", "noteTextColor": "#10161d"}, "flowchart": {"subGraphTitleMargin": {"top": 4, "bottom": 16}}, "sequence": {"wrap": true, "width": 190, "actorMargin": 30}}}%%
flowchart TB
    NAV["<b>Navegador</b><br/>site e passkey do aparelho"]:::pessoa
    B["<b>bff-banco-usp</b><br/>páginas e sessão;<br/>guarda o token"]:::servico
    A["<b>tabelas-api-banco-usp</b><br/>API: regras de negócio,<br/>login e cifra"]:::servico
    subgraph REGRAS["regras-banco-usp"]
        O[("<b>Oracle</b><br/>ambientes, auditoria,<br/>disco cifrado")]:::dado
        S["<b>scripts</b><br/>contas, schemas,<br/>hardening"]:::servico
        V[("<b>Vault</b><br/>segredos")]:::dado
    end
    NAV -- "cookie de sessão<br/>(nunca o token)" --> B
    B -- "segredo do BFF<br/>+ token" --> A
    A -- "conta de execução:<br/>só lê e grava linhas" --> O
    A -. "conta de migração,<br/>só na subida" .-> O
    S -- "criam e<br/>endurecem" --> O
    S -. "guardam<br/>senhas" .-> V

    classDef pessoa fill:#cfe0ff,stroke:#2f5fb3,color:#10254a
    classDef servico fill:#bfeae4,stroke:#0b7c70,color:#08302b
    classDef dado fill:#ddd0fb,stroke:#6b46b8,color:#28174e
```
Como se encaixam: `navegador → bff-banco-usp → tabelas-api-banco-usp → Oracle`, com o banco, os
schemas protegidos e o Vault montados pelo `regras-banco-usp`. O que liga cada par:

- **regras ↔ API**: o `create-api-account.ps1` (regras) cria as contas de banco da API (e, com
  `-OutEnvFile`, grava o `.env` dela); as tabelas de log, login e sessão são criadas pelas regras e só usadas pela API.
- **API ↔ BFF**: um segredo compartilhado (`BFF_SEGREDO`, gerado pelo
  `gerar-segredo-do-bff.ps1` da API nos dois `.env`). Sem ele a API não atende ninguém.
## O que já existe

- **Cadastros em torno de `PESSOA`:** `EMPRESA`, `FILIAL`, `PESSOA` (cliente, colaborador, sócio ou
  fornecedor, conforme o campo `TIPO`) e as tabelas auxiliares `CONTATO` e `ENDERECO`, que servem a
  uma filial ou a uma pessoa.
- **API REST** para todos eles (criar, listar com paginação, buscar, atualizar, excluir), com
  validações de CNPJ/CPF/UF, regras de negócio e erros no formato RFC 9457.
- **Logs da aplicação** num schema separado (`KAWASHI_ENV_<AMBIENTE>_LOG`), em que a API só insere:
  quem mudou qual registro, encadeado por hash, e cada chamada à API.
- **Confiança que depende da rede:** o computador marcado como de confiança só dispensa o código na mesma
  rede em que foi marcado; de outro lugar, a API pede o código. E cada um vê a **atividade da própria
  conta** (entradas, recusas, trocas, com IP e hora).
- **Avaliação por cenários** (desde 29/12/2026): 41 situações de acesso legítimo e indevido, com o
  resultado e a trilha de auditoria como evidência, em [`docs/avaliacao.md`](docs/avaliacao.md).
- **Login por passkey** (desde 20/11/2026): a conta nasce de um convite de uso único, a pessoa
  cadastra a passkey do aparelho (digital, rosto ou PIN) ou cria uma senha, e recebe 10 códigos de
  recuperação. Token opaco (15 min renovados com o uso, teto de 8 h, até 3 sessões), bloqueio por IP,
  detecção de aparelho clonado (contador). As tabelas ficam nos schemas `_LOGIN` e `_SESSAO`, criados
  pelo repositório de regras. A passkey continua sendo a forma mais forte de entrar.
- **Login por senha, com 2FA** (desde 25/11/2026): num computador sem Windows Hello e sem Bluetooth, o
  Windows só oferecia chave USB para a passkey, e entrar ficava difícil demais. Agora a pessoa também
  entra com e-mail (ou nome de usuário, ou celular, se ligar isso) e senha. A senha é guardada em
  Argon2id (Bouncy Castle, parâmetros mínimos da OWASP); o segundo fator é um app autenticador (TOTP,
  com o QR code gerado na própria API pela ZXing), opcional mas recomendado, e **obrigatório para
  administrador** que entra com senha. Há "confiar neste computador" por 30 dias (cookie `HttpOnly` do
  BFF, só o hash no banco), bloqueio da senha da conta depois de 5 erros em 15 minutos (além do bloqueio
  por IP), "esqueci minha senha" por e-mail (só para quem já tem senha) e a mesma resposta para conta
  inexistente e senha errada. Quem perde o app autenticador o desliga com um código de recuperação. Detalhes em "Login por senha", em
  [`docs/api-e-regras.md`](docs/api-e-regras.md).
- **A API só atende o BFF** ([`bff-banco-usp`](https://github.com/caioteixeir4/bff-banco-usp), o servidor do site): todo pedido
  precisa de um segredo compartilhado. O token nunca chega ao navegador; ele fica guardado no BFF, e o
  navegador recebe só um cookie de sessão `HttpOnly`.
- **Autorização multiempresa** (desde 23/11/2026): cada sessão vive dentro de uma empresa, e uma
  empresa não enxerga a outra (404). Perfis por empresa (ADMINISTRADOR, OPERADOR, CONSULTA, e os que o
  administrador criar), permissão conferida em toda rota, só o administrador dá cargo e escolhe o que cada
  cargo vê das pessoas (quais tipos e quais dados: um empregado pode ver só o nome dos clientes), toda empresa
  com pelo menos um administrador, e um log de cada troca de cargo gravado pelo próprio banco. Empresa
  nova só pelo administrador da plataforma, que não enxerga os dados das empresas.
- **Dados pessoais protegidos (LGPD):** CPF/CNPJ de pessoa, e-mail e telefone são gravados
  **cifrados** pela API (AES-256-GCM, chave fora do banco) e saem **mascarados** nas respostas; o valor
  inteiro só por um caminho de "revelar", que fica no log de acesso. O disco do banco também é cifrado
  (TDE, no repositório de regras).
- **Termos de uso e política de privacidade (LGPD)** (desde 23/11/2026): a pessoa só usa o sistema
  depois de aceitar as versões vigentes (`GET /api/auth/termos`, `POST /api/auth/termos/aceite`);
  enquanto isso, toda rota de negócio responde 403 "Aceite os termos". O aceite guarda a versão (com o
  SHA-256 do texto), a hora e o IP, e vai para o log de segurança. Versão nova é publicada pelo DBA, e
  todo mundo aceita de novo.
- **Barreiras contra abuso e desvio:** limite de pedidos por IP (429 com `Retry-After`), caminho fora
  da forma canônica recusado antes de qualquer filtro (`;`, `%`, `//`...), empresa inativada derruba
  as sessões dela na hora, e as checagens de empresa e permissão falham fechadas fora de um pedido.
- **Convite e avisos por e-mail** (desde 24/11/2026): o convite vai para o e-mail da PRÓPRIA pessoa; o
  administrador (ou a plataforma, no caso do primeiro administrador de uma empresa nova) vê só
  "enviado para j***@dominio". Usar o convite confirma o e-mail. Cadastrar ou remover passkey, gerar
  códigos, usar código de recuperação e recuperar o acesso geram aviso por e-mail ao dono da conta.
  Criar usuário com um e-mail que já tem conta responde igual, e quem fica sabendo é o dono do e-mail.
  No desenvolvimento, as mensagens caem no Mailpit (http://localhost:8025).
- **Confirmar com a passkey antes do que é sensível** (desde 24/11/2026): operações da conta (passkeys,
  códigos) e as que dão poder (criar usuário, trocar cargo, mudar permissões, convite, empresas da
  plataforma) exigem que a pessoa tenha se confirmado nos últimos 5 minutos: com a passkey ou, desde
  25/11/2026, com a senha (mais o código do app autenticador, se tiver 2FA). Senão, `403 "Confirme com
  sua passkey"`, e o site pede a confirmação sozinho. Uma sessão roubada não vira poder sem o aparelho
  ou a senha.
- **Convite de vínculo** (desde 24/11/2026): o administrador dá acesso a quem JÁ tem conta em outra
  empresa. A pessoa recebe um e-mail e só ganha acesso se ela mesma aceitar, logada na conta dela.
  Fica registrado, sem poder mudar depois, quem convidou, quando, de qual IP, para qual empresa e cargo,
  e quem respondeu; o acesso criado aponta para o convite. Criar usuário com um e-mail que já tem conta
  também vira um convite desses.
- **Bloqueio por IP com IPv6 por bloco:** as falhas e o limite de pedidos contam pelo IPv4 ou pelo bloco
  /64 do IPv6.
- **Segredos pelo Vault (pronto, ainda desligado):** com um papel AppRole, a API lê as chaves de cifra,
  o segredo do BFF e as senhas do banco do Vault na subida (`compartilhado/SegredosDoVault`), e não
  sobe sem ele; sem o papel, lê do `.env`. Liga-se quando o Vault de desenvolvimento ganhar
  persistência.
- Migrações versionadas (Flyway) e testes de integração contra o Oracle real, pelo mesmo caminho de
  produção (proxy).

Documentação:

- [`docs/diagramas.md`](docs/diagramas.md): **comece por aqui.** O sistema inteiro em 12 temas, com legenda:
  contexto, contêineres, login por risco, vida da sessão, trilha de auditoria, ameaças e controles.
- [`docs/avaliacao.md`](docs/avaliacao.md): como a arquitetura é avaliada, o que do projeto de pesquisa
  está em cada lugar do código, as decisões que mudaram o projeto e os limites. O último resultado está em
  [`docs/avaliacao/resultado.md`](docs/avaliacao/resultado.md), e todas as rodadas, no
  [histórico](docs/avaliacao/rodadas/README.md).
- [`docs/modelo-de-dados.md`](docs/modelo-de-dados.md): as tabelas, os schemas e o porquê de cada
  decisão.
- [`docs/diagrama-tabelas.html`](docs/diagrama-tabelas.html): o diagrama, campo a campo (abrir no
  navegador).
- [`docs/como-atualizar-diagramas.md`](docs/como-atualizar-diagramas.md): mudou uma tabela, um campo ou um
  fluxo? A receita curta para acertar os desenhos, e o teste que confere.
- [`docs/api-e-regras.md`](docs/api-e-regras.md): endpoints, regras, logs, concorrência.

## Rodando

**No Docker, junto com o banco** (o jeito mais curto): compile (`mvn -o package -DskipTests`, aqui e no
`bff-banco-usp`) e, em `regras-banco-usp/infra/`, rode `docker compose --profile apps up -d --build
--no-deps api bff`. A imagem (`Dockerfile`) só leva o `.jar` (o `.dockerignore` deixa o `.env` de fora);
os segredos chegam pelo `.env` deste projeto (`env_file` no compose). A API fica só na rede do Docker:
quem chega nela é o BFF (o site, em http://localhost:9090). Para os testes e o roteiro HTTP, rode a API
pelo Maven, como abaixo.

**Pelo Maven:**

Pré-requisitos: JDK 24, Maven 3.9 e o banco do `regras-banco-usp`
no ar (`docker compose up -d` dentro de `infra/`).

1. **Crie as duas contas da API** no repositório de regras. As duas entram no Oracle por proxy e
   vão para o mesmo `.env` local deste projeto (ignorado pelo git):

   ```powershell
   cd ..\regras-banco-usp\infra\scripts
   ./create-api-account.ps1 -Username API_TESTE_DEV_EXEC -Ambiente TESTE_DEV -OutEnvFile ..\..\..\tabelas-api-banco-usp\.env
   ./create-api-account.ps1 -Username API_TESTE_DEV      -Ambiente TESTE_DEV -Papel Migracao -OutEnvFile ..\..\..\tabelas-api-banco-usp\.env
   ```

   A primeira é a de **execução**: atende os pedidos e só lê e grava linhas. A segunda é a de
   **migração**: entra como dona das tabelas e só é usada na subida, pelo Flyway. Ver "Contas de
   banco" em [`docs/api-e-regras.md`](docs/api-e-regras.md).

2. **Gere as chaves de cifra** dos dados pessoais (uma vez só; vão para o `.env` e uma cópia para o
   Vault, nunca para a tela):

   ```powershell
   .\scripts\gerar-chaves-de-cifra.ps1
   ```

   **Perder a `CIFRA_CHAVE_DADOS` é perder os dados cifrados.** O Vault de desenvolvimento é em
   memória: depois de reiniciá-lo, reponha a cópia com `-SoCopiarParaOVault`.

3. **Gere o segredo do BFF** (vai para o `.env` daqui e para o do `bff-banco-usp`, e uma cópia para o
   Vault; nunca para a tela). Sem ele nem a API nem o BFF sobem:

   ```powershell
   .\scripts\gerar-segredo-do-bff.ps1
   ```

4. **Crie a primeira empresa, com o administrador dela.** O script não cria senha: o administrador
   recebe um **link de convite** de uso único (24 h), que vai para o Vault e não aparece na tela. No
   link, a pessoa cria uma senha ou cadastra a passkey, e recebe os códigos de recuperação. Quem perdeu tudo ganha um convite
   novo com `-UsuarioId`:

   ```powershell
   .\scripts\criar-usuario.ps1 -PrimeiraEmpresa -Cnpj 00.000.000/0000-00 -RazaoSocial "Minha Empresa LTDA" -Cpf 000.000.000-00 -Nome "Seu Nome" -Email voce@empresa.com.br
   ```

   Para ele também criar as próximas empresas, dê a ele o papel de administrador da plataforma (o script
   acima mostra o comando pronto, com o id): `infra\scripts\conceder-admin-plataforma.ps1`, no
   `regras-banco-usp`. Dali em diante, empresas e usuários nascem pelo site.

5. **Suba a API** (as migrações rodam sozinhas na primeira vez):

   ```bash
   mvn spring-boot:run
   ```

6. **Rode os testes** (todos, contra o Oracle real):

   ```bash
   mvn test
   ```

7. **HTTPS** (opcional no desenvolvimento, obrigatório fora dele). Gera um certificado autoassinado
   para `localhost` e liga o HTTPS obrigatório no `.env`:

   ```powershell
   .\scripts\gerar-certificado-dev.ps1
   ```

   Depois disso a API sobe em `https://localhost:8080` e recusa HTTP puro. Os testes não são
   afetados: eles fixam a própria configuração de HTTPS.

Configuração, por variável de ambiente ou pelo `.env`:

| Variável | Para quê | Padrão |
|---|---|---|
| `DB_URL` | URL JDBC | `jdbc:oracle:thin:@//localhost:1521/FREEPDB1` |
| `DB_SCHEMA` | Schema do ambiente, onde ficam as tabelas (`KAWASHI_ENV_<AMBIENTE>`) | sem padrão |
| `DB_USER` | Conta de **execução**, no formato `CONTA[KAWASHI_ENV_<AMBIENTE>_APP]` | sem padrão |
| `DB_PASSWORD` | Senha da conta de execução | sem padrão |
| `DB_MIGRACAO_USER` | Conta de **migração**, no formato `CONTA[KAWASHI_ENV_<AMBIENTE>]` | sem padrão |
| `DB_MIGRACAO_PASSWORD` | Senha da conta de migração | sem padrão |
| `DB_POOL_MAX` | Tamanho máximo do pool de conexões | `10` |
| `PORT` | Porta | `8080` |
| `EXIGIR_HTTPS` | `true` recusa pedido a `/api/**` que não chegou por HTTPS | `false` |
| `SSL_ATIVO`, `SSL_KEYSTORE`, `SSL_KEYSTORE_PASSWORD` | HTTPS direto na aplicação (keystore PKCS12) | desligado |
| `BFF_SEGREDO` | Segredo compartilhado com o BFF (cabeçalho `X-Kawashi-Bff`), pelo menos 32 caracteres. Sem ele a API não sobe | sem padrão |
| `WEBAUTHN_RP_ID` | Domínio do **site** (do BFF) para as passkeys. Trocar o domínio invalida as passkeys cadastradas | `localhost` |
| `WEBAUTHN_ORIGENS` | Endereços exatos de onde o navegador faz a cerimônia, separados por vírgula | `http://localhost:9090` |
| `WEBAUTHN_RP_NOME` | Nome que o aparelho mostra | `Kawashi` |
| `CIFRA_CHAVE_DADOS`, `CIFRA_CHAVE_INDICE` | Chaves (32 bytes em base64) que cifram os dados pessoais e geram a impressão digital deles. Sem elas a API não sobe | sem padrão |
| `LIMITE_PEDIDOS_POR_MINUTO` | Pedidos por minuto de um mesmo IP de navegador; passou, `429` | `600` |
| `MAIL_HOST`, `MAIL_PORT` | Servidor SMTP dos convites e avisos (no desenvolvimento, o Mailpit do repositório de regras) | `localhost`, `1025` |
| `MAIL_USUARIO`, `MAIL_SENHA`, `MAIL_AUTH`, `MAIL_TLS` | Login e STARTTLS do SMTP (em produção, `MAIL_AUTH=true` e `MAIL_TLS=true`) | vazios, `false`, `false` |
| `EMAIL_REMETENTE` | De quem o e-mail sai | `nao-responda@kawashi.invalid` |
| `SITE_URL` | Endereço do site (o BFF), que vai no link do convite | `http://localhost:9090` |
| `VAULT_ADDR`, `VAULT_ROLE_ID`, `VAULT_SECRET_ID`, `VAULT_AMBIENTE` | Papel AppRole do Vault (gravados pelo `criar-approle.ps1 -Ligar`, no repositório de regras). Com eles, as senhas do banco, as chaves de cifra e o `BFF_SEGREDO` vêm do Vault na subida e valem mais que o `.env`; a API não sobe sem o Vault. Todos ou nenhum; `VAULT_AMBIENTE` sai do `DB_SCHEMA` se faltar | vazios (lê do `.env`) |

As senhas também ficam no Vault, em `kawashi-secrets/api/<conta>`. O schema de log é deduzido
sozinho (`DB_SCHEMA` seguido de `_LOG`). A saúde da aplicação fica em `/actuator/health`.

## O banco guarda estrutura, a API guarda regra

| O banco garante | A API garante |
|---|---|
| Tipo, tamanho máximo e `NOT NULL` de cada coluna | Mensagem clara em português para cada campo inválido (400) |
| Formato (`CHECK`): CNPJ com 14 dígitos, CPF com 11, UF com 2 letras, CEP com 8 | Dígito verificador de CNPJ e CPF, UF que existe de verdade, e-mail e telefone válidos |
| Os valores possíveis de `TIPO` e `NATUREZA`; participação só em sócio, cargo só em colaborador | Participação obrigatória para sócio; soma das participações até 100% |
| Unicidade (`UNIQUE`) e chaves estrangeiras; contato e endereço com exatamente um dono | Duplicidade (409), pai inexistente (404), registro com dependentes (409) |
| Nada além disso | Pai inativo não recebe filho novo, só a matriz é empresa, filial herda a raiz do CNPJ, um único principal, imutabilidade de documento e tipo |

Se uma restrição do banco for violada sem que a API a tenha antecipado, o cliente recebe um 409
genérico e o log guarda a causa real. As regras importantes são checadas antes, na camada de
serviço, com mensagem própria.

## Migrações (Flyway)

Ficam em `src/main/resources/db/migration`. A regra é a do Flyway: **uma migração aplicada nunca é
editada**; qualquer mudança de estrutura é uma migração nova. O Hibernate roda com
`ddl-auto=validate`: ele só confere se as entidades batem com as tabelas, e a aplicação não sobe se
não baterem.

- `V1` a `V4`: o primeiro modelo (uma tabela por papel: `CLIENTE`, `SOCIO`...).
- `V5`: troca pelo modelo em torno de `PESSOA`. Ela **não converte dados**: recusa rodar se alguma
  tabela antiga tiver linhas, em vez de apagar em silêncio. O modelo antigo só existiu em
  desenvolvimento.
- `V6`: CPF/CNPJ da pessoa e valor do contato passam a ser guardados cifrados (`DOCUMENTO_CIFRADO` +
  `DOCUMENTO_INDICE`, `VALOR_CIFRADO` + `VALOR_INDICE`). Também **não converte dados** (cifrar exige a
  chave, que o banco não tem): recusa rodar se `PESSOA` ou `CONTATO` tiverem linhas.

As tabelas de **log não são criadas aqui**, e sim pelo repositório de regras
(`infra/oracle-init/11_schema_log.sql`). É de propósito: quem cria uma tabela é dono dela e consegue
apagar as linhas. Com o dono sendo um schema em que ninguém loga, "a API só insere no log" deixa de
ser promessa e vira permissão do banco.

## Testes

Testes de integração sobem a aplicação inteira, conectam no Oracle real como conta de API (por
proxy) e chamam os endpoints por MockMvc. Cada teste roda numa transação que é desfeita no fim,
então não sobra dado no banco e os testes não interferem entre si. Os documentos usados são
CNPJ/CPF válidos e aleatórios (`GeradorDeDocumentos`), nunca reais.

A suíte tem **257 testes** (última execução completa, 30/12/2026, todos passando). Toda
chamada à API nos testes finge vir do BFF (`testes/Api` manda o segredo de teste e um IP de navegador)
e vai com token: `testes/UsuarioDeTeste` cria a empresa, os perfis, o usuário e o vínculo de
ADMINISTRADOR (dentro da transação do teste, que é desfeita) e emite o token preso à empresa. Cada
`api.empresa()` cria outra empresa do mesmo usuário e troca a sessão para ela pela rota real
`/api/auth/empresa`, então todo teste passa pelo isolamento de verdade. A cerimônia de passkey de verdade é testada com `testes/AutenticadorDeTeste`, um
"aparelho" em Java que gera a chave P-256, monta o CBOR e assina como um autenticador real; a API o
verifica com o WebAuthn4J sem atalho nenhum. É menor que a do modelo antigo (296): são menos tabelas,
e os testes foram reescritos mais densos, vários casos por teste.

| Grupo | Testes |
|---|---|
| `DiagramasTest` e `DiagramasBancoTest` (os desenhos usam o padrão de cores e batem com o modelo das tabelas; o modelo bate com o Oracle: campos, tipos, chaves, regras e índices) | 7 |
| `EmpresaEFilialApiTest` (a plataforma cria a empresa com o primeiro administrador e não enxerga os dados; inativada, a sessão de quem estava nela cai; administrador de empresa não usa as rotas da plataforma; cada sessão só vê a sua empresa; filiais) | 14 |
| `AutorizacaoApiTest` (nenhuma rota sem regra; cadastros de outra empresa dão 404 em todas as rotas; CONSULTA só lê, OPERADOR não revela nem mexe em usuários; sem empresa só dá para escolher; troca de cargo vale na hora e fica no log com de/para e quem; a empresa nunca fica sem administrador; desativar tira o acesso, inclusive por outro caminho; perfis editáveis, menos o ADMINISTRADOR; renomear, desativar e reativar) | 19 |
| `LiberacaoDeGestaoApiTest` (só o ADMINISTRADOR libera a um cargo o cuidado dos usuários ou dos cargos; quem recebe não muda o próprio cargo, não mexe em quem pode mais e não dá o que não tem; convite de quem perdeu a liberação não vale; o banco recusa mesmo se a API não conferir) | 6 |
| `PessoaApiTest` (tipos, natureza e documento, participação, soma dos sócios) | 15 |
| `VisaoDePessoasApiTest` (o cargo que só vê o nome dos clientes não recebe CPF, contato nem endereço por rota nenhuma; cada permissão abre só o seu dado; revelar documento não revela contato; dado oculto não ordena a lista nem se altera; mudar o cargo vale na hora; campo novo na resposta precisa ser classificado) | 11 |
| `ContatoEEnderecoApiTest` (as mesmas regras com dono filial e dono pessoa) | 12 |
| `LogDaAplicacaoTest` (rastro de cada mudança, encadeamento, o que a API não consegue fazer no log) | 7 |
| `ServidorRealTest` (porta real: 12 pedidos simultâneos contra as travas e contra o log, corpo fragmentado) | 8 |
| `DocumentosTest` (CNPJ, CPF, UF, sem banco) | 31 |
| `ConexaoProxyTest` (as duas contas de banco; a de execução não cria, altera nem apaga tabela) | 6 |
| `PasskeyApiTest` (com a sessão do banco forçada em −05:00: convite, entrar, desafio de uso único e desafio vencido, token vencido, origem e domínio conferidos, verificação da pessoa exigida, clone com a mesma credencial, contador que volta, código de recuperação só para cadastrar passkey, remoção derruba as sessões da passkey, sair, bloqueio por IP, a exigência do BFF) | 29 |
| `ConexaoCifradaTest` (o banco exige cifra: a conexão normal funciona, um cliente que recusa cifrar é barrado com `ORA-12660`) | 3 |
| `HttpsObrigatorioTest` (HTTP puro recusado, cabeçalhos de segurança) | 4 |
| `TratadorDeErrosTest` | 2 |
| `CifraDeDadosTest` (cifra, impressão digital, adulteração, chave errada, máscaras; sem banco) | 11 |
| `TermosApiTest` (sem aceite, nada de negócio nem da plataforma: 403; aceite parcial continua pendente; aceite grava versão, IP e hora, não duplica e vai para o log de segurança; versão que não é a vigente: 422 e nada gravado) | 3 |
| `RevisaoDeSegurancaApiTest` (as correções da revisão de 23/11/2026: convite só para conta que é só desta empresa; convites antigos vencem; empresa inativada derruba as sessões; revelar exige ver a pessoa e o documento; falha fechada numa thread sem pedido; caminho com `;`, `%61` ou `//` recusado antes dos filtros) | 6 |
| `LimiteDePedidosTest` (com limite baixo: o sexto pedido do minuto recebe 429 com `Retry-After`, outro IP segue) | 1 |
| `SegredosDoVaultTest` (contra um Vault falso local, sem banco: os quatro caminhos, valores na frente do `.env`, token revogado, outro ambiente e papel errado impedem a subida) | 3 |
| `EmailEConfirmacaoApiTest` (o convite vai ao e-mail da pessoa e usá-lo confirma o e-mail; e-mail que já tem conta responde igual e só o dono fica sabendo; operação sensível sem passkey recente pede confirmação, a passkey de outra conta não confirma, a própria libera; aviso por e-mail; falhas de um bloco IPv6 /64 bloqueiam o bloco) | 4 |
| `IpsTest` (IPv4 inteiro, IPv6 pelo bloco /64, IPv4 dentro de IPv6; sem banco e sem DNS) | 4 |
| `ConviteDeVinculoApiTest` (o convidado aceita e fica registrado quem convidou, quando, de qual IP, com o acesso apontando para o convite e os dois logs; só o convidado responde, recusa e cancelamento não dão acesso; resposta sempre igual e confirmação com passkey exigida) | 3 |
| `DadosPessoaisCifradosTest` (o que fica na tabela, unicidade pela impressão digital, máscara, revelar com rastro, cifra adulterada por fora) | 13 |
| `login/SenhaApiTest` (convite com senha, senha fraca recusada; link de redefinir não cadastra passkey; entra pelo e-mail, pelo nome de usuário e, com 2FA e a opção ligada, pelo celular; a mesma recusa para conta inexistente, senha errada e conta sem senha; erros repetidos bloqueiam a senha da conta mesmo vindo de IPs diferentes; nome de usuário que é o nome, só números ou repetido; 2FA: código errado dá outra chance, o mesmo código não vale duas vezes; computador de confiança só para a própria conta; administrador sem 2FA só ativa o 2FA; desligar o 2FA com um código atual; quem perdeu o app o desliga só com um código de recuperação, e o administrador tem de ativar de novo; esqueci só para quem tem senha, redefinir derruba tudo e pede o código com 2FA; trocar a senha pede a atual e derruba as outras sessões; operação sensível confirmada com a senha) | 27 |
| `login/SenhasETotpTest` (Argon2id com sal aleatório, senha fraca, nome de usuário que é o nome, celular com o código do país, TOTP contra os vetores da RFC 6238, um passo de cada lado e passo já usado, QR code como matriz de 0 e 1; sem banco) | 7 |
| `CorreioSmtpTest` (servidor de e-mail lento não segura quem pediu; uma mensagem recusada não derruba as seguintes; nada se perde ao encerrar; sem banco) | 1 |

Cada correção da revisão foi conferida quebrando o código de propósito: sete mutações (convite liberado para quem tem outra empresa, convites pendentes que não vencem, validação que ignora a empresa inativa, inativar sem revogar, revelar sem exigir leitura, conferência liberada fora de um pedido, caminho torto aceito), e cada uma derrubou o teste certo. A primeira versão do teste de "fora de um pedido" não pegava a mutação (o Spring põe um pedido falso na thread do teste); ele passou a rodar numa thread nova.

Os itens de 24/11/2026 também: oito mutações (o segredo do convite voltando para quem pediu, sem a resposta neutra, convite sem a marca de e-mail, rota de poder sem confirmação, operação da conta sem confirmação, confirmação aceitando a passkey de outra pessoa, IPv6 por endereço exato, sem o aviso de códigos novos), e cada uma derrubou o teste certo.

O convite de vínculo também: cinco mutações (acesso sem apontar para o convite, convite sem o IP de quem convidou, resposta que revela e-mail sem conta, convite de outra pessoa aceito, convite cancelado ainda valendo), e cada uma derrubou o teste certo.

O `ServidorRealTest` é a exceção à transação desfeita: precisa gravar de verdade para disputar as
travas. Ele usa um usuário e uma empresa **fixos** (criados na primeira execução), porque perfis e
vínculos não se apagam; apaga os cadastros que criou dentro dela, e as linhas de log ficam, porque a
API não tem como apagá-las.

**Preparo único para os testes da plataforma:** o usuário fixo (`servidor-real@teste.kawashi.invalid`)
precisa ser administrador da plataforma, e isso só se concede pelo banco. Rode uma vez, no repositório
de regras, `infra/scripts/conceder-admin-plataforma.ps1 -Ambiente TESTE_DEV -UsuarioId <id> -Motivo
"testes da plataforma"`. Sem isso, os testes da plataforma falham dizendo o que rodar.

Como a transação do teste mantém a sessão aberta, ela esconde um tipo de erro de produção. Por isso
existe também um roteiro por **HTTP real**, [`scripts/smoke-http.ps1`](scripts/smoke-http.ps1): com
a API no ar, trabalha dentro da empresa da sessão da conta de teste (filial, pessoas de cada tipo,
contatos e endereços), cria empresas pela plataforma e confere que não enxerga os dados delas, viola
as regras de propósito (56 verificações numa rodada normal, algumas a mais na primeira, quando a conta cadastra a passkey e aceita os termos, incluindo a exigência do
BFF, login por passkey, desafio de uso único, isolamento entre empresas, perfis, máscara, revelar e
logout), apaga os cadastros que criou e inativa as empresas criadas (empresa com perfis não se apaga).

```bash
PORT=18080 mvn spring-boot:run          # em um terminal
```

```powershell
.\scripts\criar-usuario.ps1 -PessoaId 42 -Email smoke@teste.kawashi.invalid   # só na primeira vez
.\scripts\smoke-http.ps1 -Base http://localhost:18080 -UsuarioId 7
```

O roteiro fala com a API como o BFF (lê o `BFF_SEGREDO` do `.env`, sem mostrar) e entra com uma
**passkey de software** ([`scripts/passkey-de-software.ps1`](scripts/passkey-de-software.ps1)) de uma
conta de teste. Na primeira vez ele lê o convite do Vault, cadastra a passkey e guarda a chave no
Vault (`kawashi-secrets/smoke-passkey/<AMBIENTE>/<usuario>`); nas seguintes, entra com ela. Passkey de
software só serve para conta de teste do desenvolvimento: a chave fica no Vault, e não presa num
aparelho. No fim faz logout e confere que o token parou de valer. A conta precisa ter acesso a uma
empresa (a do `ServidorRealTest`) e, para a parte da plataforma, ser administradora da plataforma.
Última execução: 29/12/2026, 59 ok (inclusive o convite do administrador novo chegando ao Mailpit), contra a conta fixa de teste (usuário 108 do
`TESTE_DEV`). O Vault de desenvolvimento esquece a chave da passkey de software quando reinicia:
depois disso, gere um convite novo (`criar-usuario.ps1 -UsuarioId 108`) e o roteiro cadastra outra.

## Armadilhas encontradas pelo caminho

- **Spring Boot 4 mudou classes de pacote.** Por exemplo, `PropertyReferenceException` passou para
  `org.springframework.data.core` e `AutoConfigureMockMvc` para
  `org.springframework.boot.webmvc.test.autoconfigure`. Em caso de dúvida, listar as entradas do jar
  em vez de adivinhar.
- **`open-in-view` está desligado**, e os controladores montam a resposta depois que a transação do
  serviço fechou. Por isso as entidades guardam o pai só pela chave (`empresaId`, `filialId`,
  `pessoaId`), sem associação JPA: nada na resposta depende de carga preguiçosa.
- **O Oracle mede `VARCHAR2(n)` em bytes por padrão**, e o banco é `AL32UTF8`: letra acentuada
  ocupa 2 bytes. As colunas de texto livre são `VARCHAR2(n CHAR)`.
- **Falta de privilégio tem dois códigos.** Pelo `sqlplus` aparece `ORA-01031`; pelo JDBC do Oracle
  23, o mais específico `ORA-41900`. Os testes aceitam os dois.
- **Com o BFF na frente, o IP da conexão é sempre o do BFF.** Se a API bloqueasse por ele, uma pessoa
  errando bloquearia todo mundo. O BFF manda o IP do navegador em `X-Kawashi-Ip-Cliente`, e a API só
  acredita nesse cabeçalho depois de conferir o segredo (senão qualquer um inventaria o próprio IP).
- **O PowerShell 5.1 atrapalha quem passa segredo para o Vault.** Pela entrada padrão ele põe um BOM
  na frente; em argumento ele estraga aspas duplas. Os scripts passam o valor por variável de
  ambiente (`docker exec -e NOME`, sem `=valor`), que não aparece nem na linha de comando.
- **Duas transações na mesma thread se travam para sempre.** Cada teste roda numa transação, e criar
  um usuário grava no log encadeado, o que trava a linha de controle da corrente até o fim do teste.
  Um apoio de teste que abria uma segunda transação (`REQUIRES_NEW`) para gravar no mesmo log ficava
  esperando a primeira, que esperava ele: a suíte parava sem erro. O apoio passou a só ler.
- **A prova pelo avesso acha teste que falta.** Quebrar a checagem do vínculo dentro do token não
  derrubou nenhum teste: desativar pela API também revoga as sessões, então a checagem nunca era
  exercitada. Entrou o teste do vínculo desativado direto no banco.
- **O Maven não recompila um arquivo restaurado com a data antiga.** Ao conferir um teste quebrando o
  código de propósito, restaurar o arquivo com `mv` do backup deixou a classe quebrada compilada. Depois
  de restaurar, `touch` no arquivo (ou `mvn clean`).

## Pendências

- **Localização é a rede de origem, não o país.** Quem ataca de dentro da mesma rede não é percebido por
  esta regra (ver "As diferenças", em [`docs/avaliacao.md`](docs/avaliacao.md)).
- **Senhas na linha de comando do Docker:** scripts antigos do repositório de regras passam o token do
  Vault em `docker exec -e VAULT_TOKEN=valor`, visível a quem lista os processos **desta** máquina.
- **O log de alteração não guarda o valor antigo nem o novo**, só que o registro mudou.
- **Integração contínua sem o Oracle:** o `.github/workflows/testes.yml` compila tudo e
  roda os testes que não precisam do Oracle; os de integração rodam na máquina de desenvolvimento.
- **Proxy reverso:** atrás de um, o BFF precisa de `FORWARD_HEADERS=native` para mandar o IP real (ele
  avisa no log se recebe `X-Forwarded-For` sem isso).
- **E-mail que não chega:** o envio é depois do commit; se o servidor de e-mail falhar, o convite existe
  mas não chega (fica no log da aplicação), e o administrador pede outro.

## Origem

O conteúdo inicial saiu do `regras-banco-usp` na separação entre regras e tabelas. A versão
completa de antes da separação está na tag `dominio-completo-pre-separacao` (commit `cadb773`)
daquele repositório. O primeiro modelo de tabelas e sua API estão no histórico do git deste
repositório, até o commit `3fcb2d3`.
