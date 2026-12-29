# Avaliação da arquitetura

Como a arquitetura é avaliada: o que foi definido antes, como é executado, de onde sai a evidência e o
que a avaliação **não** prova. O resultado da última rodada está em
[`avaliacao/resultado.md`](avaliacao/resultado.md), e as linhas da trilha de auditoria, em
[`avaliacao/trilha.csv`](avaliacao/trilha.csv).

## Método

São duas verificações diferentes, que se completam:

| | Testes automáticos | Avaliação por cenários |
|---|---|---|
| Pergunta | cada regra continua funcionando? | a arquitetura faz o que o projeto de pesquisa promete? |
| Como | centenas de casos, em três repositórios | 28 cenários, contra o sistema em execução |
| Gravação | desfeita no fim (não sobra trilha) | de verdade, com a trilha preservada |
| Evidência | o relatório do teste | a **trilha de auditoria** que o próprio sistema gravou |
| Quando | a cada mudança | por rodada, com data e marca |

Cada cenário tem o comportamento esperado e o registro esperado escritos no roteiro **antes** da
execução, e só é **aprovado** quando os dois acontecem: a resposta certa **e** o evento certo na trilha.
Um bloqueio que funciona mas não fica registrado é reprovado.

Os critérios são os do projeto de pesquisa:

| Critério | O que precisa acontecer | Cenários |
|---|---|---|
| Concessão correta do acesso autorizado | quem tem direito entra | C01, C02, C06 |
| Bloqueio de tentativas indevidas | a tentativa é barrada e deixa registro | C03 a C05, C07 a C12, C26, C27 |
| Isolamento entre organizações | nenhum dado de uma chega à outra | C13 a C18 |
| Papéis e permissões de cada perfil | cada cargo faz só o que lhe cabe | C19 a C25 |
| Registro íntegro na trilha | o evento está lá e a corrente não quebrou | todos, e C28 |

As três condições de risco do projeto:

| Condição | Como é simulada | Cenários |
|---|---|---|
| Dispositivo confiável ou suspeito | com e sem o segredo do computador de confiança | C01, C02, C04 |
| Localização de origem | o mesmo dispositivo a partir de outra rede | C03 |
| Número de tentativas de senha | 5 erros na mesma conta; 10 erros do mesmo IP em contas diferentes | C08, C09 |

## Executar

Com o Oracle, o Vault e o Mailpit no ar e a imagem da API construída (ver o
[README](../README.md#rodando)):

```powershell
.\scripts\avaliar-cenarios.ps1 -UsuarioId 108
```

O `-UsuarioId` é uma conta de teste que administra a plataforma e já rodou o `smoke-http.ps1` (é ele que
guarda a passkey de software dela no Vault). O roteiro:

1. sobe uma API temporária, acessível só nesta máquina, e a remove no fim;
2. cria duas empresas fictícias, com administradores, um operador, um usuário de consulta e uma pessoa
   com papéis diferentes nas duas;
3. executa os cenários, cada um com um **IP de origem próprio**, das faixas reservadas para documentação
   (RFC 5737). É esse IP que liga cada linha da trilha ao cenário que a provocou;
4. lê a trilha no banco, confere os registros esperados e grava o relatório e o CSV;
5. inativa as empresas. As contas e a trilha ficam: apagar a evidência seria contra o propósito.

Leva cerca de 20 segundos. Sai com código 1 se algum cenário for reprovado.

Os dados são todos fictícios. As senhas são sorteadas a cada rodada e não são gravadas em lugar nenhum;
o relatório não contém segredo nem token.

## Do projeto de pesquisa ao código

O que o projeto de pesquisa promete, onde está e como se verifica. O texto do projeto foi ajustado em
29/12/2026 para acompanhar o que foi implementado; as decisões que levaram ao ajuste estão logo abaixo.

| Prometido | Situação | Onde está | Verificação |
|---|---|---|---|
| Autenticação centralizada, com uma identidade em várias organizações | feito | `USUARIO` + `USUARIO_EMPRESA`; `ConvitesDeVinculo` | C17, C18 |
| Controle de acesso baseado em papéis | feito | `PERFIL`, `PERMISSAO`, `@Exige`, gatilhos do `14_autorizacao.sql` | C19 a C25 |
| Isolamento entre organizações que dividem banco e esquema | feito, **na aplicação** | sessão presa à empresa; cada serviço confere o dono do registro | C13 a C18; `AutorizacaoApiTest` |
| Autenticação multifator condicionada ao dispositivo e à rede de origem; obrigatória para administradores que entram com senha | feito | `DispositivosConfiaveis`, `ServicoDeSenha` | C01 a C05 |
| Expiração de sessões | feito | token de 15 min com teto de 8 h; convite, link e confiança no computador vencem | C10, C27; `SenhaApiTest` |
| Rotação periódica das credenciais técnicas de acesso ao banco | feito | `rotate-api-password.ps1`; perfis de senha do Oracle; painel cobra aos 90 dias | `Test-CadastroDeContas` |
| Trilha de auditoria completa e íntegra | feito, com um limite | cinco logs; três encadeados por hash, com âncora no Vault | todos os cenários; C28 |
| Políticas de segurança nativas do banco | feito | perfis de senha, auditoria unificada, TDE, VPD, contas por proxy | suíte do `regras-banco-usp` |
| Dois microsserviços: o central (identidade, permissões e dados) e o intermediário (interface e sessão) | feito | a API, com os módulos `login` e `autorizacao` separados, e o BFF | C11; suíte do `bff-banco-usp` |

### As decisões que mudaram o projeto, e por quê

A primeira versão do projeto previa outra coisa nestes pontos.

- **Outra divisão dos dois microsserviços.** A primeira versão previa um serviço de autenticação e
  outro de acesso ao banco. Continuam sendo dois, divididos de outro jeito: o **BFF** (sessão e site) e a **API**
  (identidade, autorização e dados). Autenticação e dados ficaram juntos porque o cargo é conferido no
  banco a cada pedido; separados, cada pedido faria uma chamada de rede a mais, ou o cargo iria dentro
  do token e uma revogação deixaria de valer na hora. A fronteira existe no código (o módulo `login` não
  depende dos cadastros) e no banco (schemas `LOGIN` e `SESSAO` próprios, com outras permissões), então
  dá para separar depois.
- **"Localização" é a rede de origem, não o país.** O sistema compara a rede do IP (`/16` no IPv4, `/48`
  no IPv6) com a rede em que o computador foi marcado. Geolocalizar exigiria uma base de terceiros,
  menos precisa e com mais um dado pessoal para tratar. O limite: quem ataca de dentro da mesma rede não
  é percebido por esta regra (a senha continua sendo pedida).
- **MFA obrigatória só para quem administra.** Para os demais é recomendada, e o site insiste. Quem ativa
  passa pela decisão por risco.
- **A senha das pessoas não vence.** É de propósito: a NIST SP 800-63B recomenda não exigir troca
  periódica sem indício de vazamento, porque ela leva a senhas piores. No lugar há bloqueio por
  tentativas, recusa de senhas comuns e aviso por e-mail. As credenciais **técnicas** (contas de banco)
  têm prazo.
- **"Sistemas distintos"** ficou como evolução futura: a identidade serve a várias empresas num
  sistema só. Para servir a outros sistemas, faltaria dizer a qual sistema cada perfil pertence.
- **Java 24**, e não 21 como na primeira versão: foi a versão adotada no desenvolvimento, e o
  `pom.xml` a exige. Não é LTS; para um sistema em produção, o caminho seria a LTS seguinte.

### Zero Trust: o que se aplica

O projeto usa os princípios da NIST SP 800-207; não pretende ser uma implementação completa dela.

| Princípio | Aqui |
|---|---|
| Nenhuma rede é confiável por si | a API exige o segredo do BFF mesmo dentro da rede do Docker; o banco cifra toda conexão |
| Acesso por sessão, com o mínimo privilégio | token preso a uma empresa; cargo por vínculo; conta de banco que só lê e grava linhas |
| Decisão dinâmica, com contexto | dispositivo, rede de origem e tentativas mudam o que é pedido |
| Verificação contínua | conta, vínculo, empresa e cargo são relidos a cada pedido; operação sensível pede confirmação recente |
| Coleta de informação para melhorar a postura | trilha de auditoria e atividade da conta; **sem** análise automática (SIEM) nem estado do dispositivo |

## Limites

O que a avaliação não mostra, para o texto não prometer mais do que foi medido:

- **É um ambiente de desenvolvimento, numa máquina só.** Nada aqui mede desempenho, carga ou
  disponibilidade.
- **Quem avalia é quem desenvolveu.** Os cenários cobrem os ataques que o autor pensou. Um teste de
  invasão independente é o complemento natural.
- **O IP de origem é informado pelo roteiro**, que fala com a API como se fosse o BFF. O caminho real do
  IP (navegador, BFF, API) é conferido nos testes do BFF. O C11 mostra que, sem o segredo do BFF, a API
  ignora o IP informado e registra o da conexão.
- **A passkey é de software.** A cerimônia é a mesma e a assinatura é real, mas não há aparelho nem
  biometria no roteiro.
- **`LOG_ACESSO` e `TENTATIVA_LOGIN` não são encadeados por hash.** A API não consegue alterá-los, mas
  quem administra o banco conseguiria sem quebrar corrente nenhuma. Os eventos que decidem os cenários
  estão, sempre que existem, também no `LOG_SEGURANCA` ou no `LOG_PERMISSAO`, que são encadeados.
- **O que o BFF barra sozinho não chega à trilha.** Pedido sem cabeçalho contra CSRF, acima do limite do
  minuto ou para um caminho fora da lista é recusado antes da API, e não vira linha no banco.
- **O isolamento entre empresas é da aplicação.** Se um serviço novo esquecer de conferir o dono do
  registro, o banco não impede. O que protege é o teste que tenta cada rota com a empresa errada.
