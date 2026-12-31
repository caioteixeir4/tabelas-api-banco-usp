# Resultado da avaliação por cenários

Gerado por `scripts/avaliar-cenarios.ps1` em 31/12/2026 15:52, no ambiente TESTE_DEV, rodada `AVAL669509` (preliminar; commit b65e93d com mudanças sem commit; imagem 38c7812bd542). **38 de 41 cenários aprovados.**

Um cenário só é aprovado quando a resposta foi a esperada **e** o registro esperado está na trilha de auditoria. O método, os critérios e os limites estão em [`avaliacao.md`](../../../avaliacao.md); as linhas da trilha, em [`trilha.csv`](trilha.csv); as outras rodadas, no [histórico](../README.md).

| Critério | Cenários | Aprovados |
|---|---|---|
| Concessão de acesso autorizado | 3 | 0 |
| Bloqueio de acesso indevido | 11 | 11 |
| Isolamento entre empresas | 7 | 7 |
| Papéis e permissões | 19 | 19 |
| Integridade da trilha | 1 | 1 |

## Concessão de acesso autorizado

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C01 | Administrador entra com senha e código do app; marca o computador como de confiança | código pedido, depois 200 | código pedido, depois 200 | `FALTOU: LOGIN` | **Reprovado** |
| C02 | Dispositivo confiável, mesma rede: só a senha | 200, sem pedir código | 200, sem pedir código | `FALTOU: LOGIN` | **Reprovado** |
| C06 | Operador (sem poder de administrar) entra só com a senha | 200 | 200 | `FALTOU: LOGIN` | **Reprovado** |

## Bloqueio de acesso indevido

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C03 | Mesmo dispositivo confiável, mas a partir de outra rede: a confiança não vale | 200 sem token, pede o código | 200 sem token, pede o código | `AGUARDANDO_2FA` | Aprovado |
| C04 | Senha certa em dispositivo desconhecido, código do app errado | 422 | 422 | `SEGUNDO_FATOR recusada: CODIGO_2FA_INVALIDO` | Aprovado |
| C05 | Reuso de um código do app que já foi usado | 422 | 422 | `SEGUNDO_FATOR recusada: CODIGO_2FA_INVALIDO` | Aprovado |
| C07 | Senha errada e conta inexistente recebem a mesma resposta | 401 e 401, textos iguais | 401 e 401, textos iguais | `SENHA recusada: SENHA_INVALIDA; SENHA recusada: CREDENCIAL_DESCONHECIDA` | Aprovado |
| C08 | Cinco senhas erradas na mesma conta: ela é bloqueada até para a senha certa | 401 com a senha certa | 401 com a senha certa | `SENHA recusada: SENHA_INVALIDA; CONTA_BLOQUEADA` | Aprovado |
| C09 | Dez falhas do mesmo IP, em contas diferentes: o IP é bloqueado | 429 na 11ª, com conta e senha certas | 429 na 11ª, com conta e senha certas | `SENHA recusada: CREDENCIAL_DESCONHECIDA; IP_BLOQUEADO` | Aprovado |
| C10 | Link de convite já usado, tentado de novo | 401 | 401 | `CONVITE recusada: CONVITE_INVALIDO` | Aprovado |
| C11 | Pedido direto à API, sem o segredo do BFF e com IP forjado: barrado, e a trilha guarda o IP real da conexão | 403 | 403 | `GET /api/empresas/8349/filiais 403` | Aprovado |
| C12 | Token inventado | 401 | 401 | `GET /api/empresas 401` | Aprovado |
| C26 | Acesso retirado: a sessão aberta da pessoa cai na hora | 204, depois 401 | 204, depois 401 | `POST /api/usuarios/6484/desativar 204; GET /api/empresas 401; VINCULO_DESATIVADO ADMINISTRADOR de USUARIO:6484 por USUARIO:6481` | Aprovado |
| C27 | Depois de sair, o token antigo não serve | 204, depois 401 | 204, depois 401 | `LOGOUT; GET /api/empresas 401` | Aprovado |

## Isolamento entre empresas

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C13 | Administrador da A pede a empresa B, uma pessoa da B e a lista de pessoas da B | 404, 404, 404 | 404, 404, 404 | `GET /api/empresas/8350 404; GET /api/pessoas/9957 404; GET /api/empresas/8350/pessoas 404` | Aprovado |
| C14 | Administrador da A tenta inativar uma pessoa da B e criar outra lá | 404, 404 | 404, 404 | `POST /api/pessoas/9957/inativar 404; POST /api/empresas/8350/pessoas 404` | Aprovado |
| C15 | A lista de empresas de cada administrador só traz a dele | A vê 1 (a sua); B vê 1 (a sua) | A vê 1 (a sua); B vê 1 (a sua) | `GET /api/empresas 200` | Aprovado |
| C16 | O administrador da plataforma cria empresas, mas não vê os dados delas | 404, 404 | 404, 404 | `GET /api/empresas/8349 404; GET /api/pessoas/9955 404` | Aprovado |
| C17 | Uma identidade, dois papéis: na A (operador) cadastra; na B (consulta) só lê | A: 201; B: lê 200, cadastra 403 | A: 201; B: lê 200, cadastra 403 | `EMPRESA_ESCOLHIDA; POST /api/empresas/8349/pessoas 201; POST /api/empresas/8350/pessoas 403` | Aprovado |
| C18 | Com a sessão na B, a mesma pessoa não alcança a A | 404 | 404 | `GET /api/pessoas/9955 404` | Aprovado |
| C33 | O cargo Atendente existe nas duas empresas: a liberação dada na A não vale na B, e o administrador da B não mexe no cargo da A | A: mascarado; B: oculto; mexer no da A: 404 | A: mascarado; B: oculto; mexer no da A: 404 | `GET /api/pessoas/9955 200; GET /api/pessoas/9957 200; PUT /api/perfis/18040/permissoes 404`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |

## Papéis e permissões

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C19 | Consulta lê a pessoa com o documento mascarado | 200, mascarado | 200, mascarado | `GET /api/pessoas/9955 200` | Aprovado |
| C20 | Consulta tenta revelar o documento, cadastrar e listar usuários | 403, 403, 403 | 403, 403, 403 | `GET /api/pessoas/9955/documento 403; POST /api/empresas/8349/pessoas 403; GET /api/usuarios 403` | Aprovado |
| C21 | Administrador revela o documento, e a consulta fica registrada | 200, documento completo | 200, documento completo | `GET /api/pessoas/9955/documento 200` | Aprovado |
| C22 | Consulta tenta se promover a administrador | 403 | 403 | `PUT /api/usuarios/6484/perfil 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C23 | A empresa não fica sem administrador: o único tenta se rebaixar | 422 | 422 | `PUT /api/usuarios/6481/perfil 422`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C24 | Troca de cargo vale na hora, na mesma sessão (consulta vira operador e cadastra) | 204, depois 201 | 204, depois 201 | `PUT /api/usuarios/6484/perfil 204; POST /api/empresas/8349/pessoas 201; PERFIL_TROCADO CONSULTA > OPERADOR de USUARIO:6484 por USUARIO:6481` | Aprovado |
| C25 | Promovido a administrador sem 2FA: a sessão de senha para de servir até ativá-lo | 204, depois 403 | 204, depois 403 | `PUT /api/usuarios/6484/perfil 204; GET /api/empresas 403; PERFIL_TROCADO OPERADOR > ADMINISTRADOR de USUARIO:6484 por USUARIO:6481` | Aprovado |
| C29 | Cargo criado pela empresa (Atendente), só com o nome dos clientes: o documento não vem | 200, só o nome; documento oculto | 200, só o nome; documento oculto | `GET /api/pessoas/9955 200` | Aprovado |
| C30 | Atendente tenta chegar ao dado escondido por outro caminho: revelar o documento, abrir contatos e endereços, ordenar a lista pelo documento | 403, 403, 403, 400 | 403, 403, 403, 400 | `GET /api/pessoas/9955/documento 403; GET /api/pessoas/9955/contatos 403; GET /api/pessoas/9955/enderecos 403; GET /api/empresas/8349/pessoas 400` | Aprovado |
| C31 | Pessoa de um tipo que o cargo não alcança (fornecedor): não abre nem aparece na lista | 404; lista só com clientes | 404; lista só com clientes | `GET /api/pessoas/9956 404; GET /api/empresas/8349/pessoas 200` | Aprovado |
| C32 | Administrador libera o documento ao cargo Atendente: aparece na hora, na mesma sessão, e mascarado | antes oculto; 204; depois mascarado | antes oculto; 204; depois mascarado | `PUT /api/perfis/18040/permissoes 204; GET /api/pessoas/9955 200; PERMISSAO_ADICIONADA ATENDENTE: PESSOA_DOCUMENTO_LER por USUARIO:6481` | Aprovado |
| C34 | Administrador libera ao cargo Sócio cuidar dos cargos: a sessão aberta do sócio para de servir até ele ativar o 2FA | 204; 403 sem o 2FA; 200 com ele | 204; 403 sem o 2FA; 200 com ele | `PUT /api/perfis/18042/permissoes 204; GET /api/empresas 403; POST /api/auth/2fa/ativar 204; GET /api/perfis 200; PERMISSAO_ADICIONADA SOCIO: PERFIL_GERENCIAR por USUARIO:6481; TOTP_ATIVADO de USUARIO:6488` | Aprovado |
| C35 | Sócio cria um cargo que não pode mais do que o dele (Recepção) e o dá ao atendente | 201, 204 | 201, 204 | `POST /api/perfis 201; PUT /api/usuarios/6486/perfil 204; PERFIL_CRIADO RECEPCAO por USUARIO:6488; PERFIL_TROCADO ATENDENTE > RECEPCAO de USUARIO:6486 por USUARIO:6488` | Aprovado |
| C36 | Sócio tenta virar administrador, promover o atendente a administrador e rebaixar o administrador | 403, 403, 403 | 403, 403, 403 | `PUT /api/usuarios/6488/perfil 403; PUT /api/usuarios/6486/perfil 403; PUT /api/usuarios/6481/perfil 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C37 | Só o administrador dá ou tira a liberação: o sócio tenta dá-la a um cargo novo, dá-la à Recepção e mudar a do próprio cargo | 403, 403, 403 | 403, 403, 403 | `POST /api/perfis 403; PUT /api/perfis/18043/permissoes 403; PUT /api/perfis/18042/permissoes 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C38 | Sócio tenta dar o que ele mesmo não tem: ver o documento inteiro | 403 | 403 | `PUT /api/perfis/18043/permissoes 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C39 | As liberações são separadas: quem só cuida dos cargos não tira o acesso de ninguém nem convida | 403, 403 | 403, 403 | `POST /api/usuarios/6486/desativar 403; POST /api/usuarios/convites-de-vinculo 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C40 | Administrador troca a liberação do sócio para a dos usuários: na mesma sessão, ele tira o acesso do atendente e já não cria cargo | 204; 204, 403 | 204; 204, 403 | `PUT /api/perfis/18042/permissoes 204; POST /api/usuarios/6486/desativar 204; POST /api/perfis 403; PERMISSAO_ADICIONADA SOCIO: USUARIO_GERENCIAR por USUARIO:6481; PERMISSAO_REMOVIDA SOCIO: PERFIL_GERENCIAR por USUARIO:6481; VINCULO_DESATIVADO RECEPCAO de USUARIO:6486 por USUARIO:6488`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C41 | Administrador tira a liberação: vale na hora, com o sócio logado | 204, depois 403 | 204, depois 403 | `PUT /api/perfis/18042/permissoes 204; GET /api/usuarios 403; PERMISSAO_REMOVIDA SOCIO: USUARIO_GERENCIAR por USUARIO:6481` | Aprovado |

## Integridade da trilha

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C28 | A corrente de hash dos três logs (alterações, segurança e permissões) está íntegra depois de tudo | 0, 0, 0 quebras | 0, 0, 0 quebras | `V_LOG_ALTERACAO_QUEBRAS; V_LOG_SEGURANCA_QUEBRAS; V_LOG_PERMISSAO_QUEBRAS` | Aprovado |
