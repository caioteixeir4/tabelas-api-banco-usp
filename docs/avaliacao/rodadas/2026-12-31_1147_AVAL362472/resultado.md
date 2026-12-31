# Resultado da avaliação por cenários

Gerado por `scripts/avaliar-cenarios.ps1` em 31/12/2026 11:47, no ambiente TESTE_DEV, rodada `AVAL362472`. **41 de 41 cenários aprovados.**

Um cenário só é aprovado quando a resposta foi a esperada **e** o registro esperado está na trilha de auditoria. O método, os critérios e os limites estão em [`avaliacao.md`](../../../avaliacao.md); as linhas da trilha, em [`trilha.csv`](trilha.csv).

| Critério | Cenários | Aprovados |
|---|---|---|
| Concessão de acesso autorizado | 3 | 3 |
| Bloqueio de acesso indevido | 11 | 11 |
| Isolamento entre empresas | 7 | 7 |
| Papéis e permissões | 19 | 19 |
| Integridade da trilha | 1 | 1 |

## Concessão de acesso autorizado

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C01 | Administrador entra com senha e código do app; marca o computador como de confiança | código pedido, depois 200 | código pedido, depois 200 | `AGUARDANDO_2FA; LOGIN; DISPOSITIVO_CONFIADO` | Aprovado |
| C02 | Dispositivo confiável, mesma rede: só a senha | 200, sem pedir código | 200, sem pedir código | `LOGIN` | Aprovado |
| C06 | Operador (sem poder de administrar) entra só com a senha | 200 | 200 | `LOGIN` | Aprovado |

## Bloqueio de acesso indevido

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C03 | Mesmo dispositivo confiável, mas a partir de outra rede: a confiança não vale | 200 sem token, pede o código | 200 sem token, pede o código | `AGUARDANDO_2FA` | Aprovado |
| C04 | Senha certa em dispositivo desconhecido, código do app errado | 422 | 422 | `CODIGO_2FA_INVALIDO` | Aprovado |
| C05 | Reuso de um código do app que já foi usado | 422 | 422 | `CODIGO_2FA_INVALIDO` | Aprovado |
| C07 | Senha errada e conta inexistente recebem a mesma resposta | 401 e 401, textos iguais | 401 e 401, textos iguais | `SENHA_INVALIDA; CREDENCIAL_DESCONHECIDA` | Aprovado |
| C08 | Cinco senhas erradas na mesma conta: ela é bloqueada até para a senha certa | 401 com a senha certa | 401 com a senha certa | `SENHA_INVALIDA; CONTA_BLOQUEADA` | Aprovado |
| C09 | Dez falhas do mesmo IP, em contas diferentes: o IP é bloqueado | 429 na 11ª, com conta e senha certas | 429 na 11ª, com conta e senha certas | `CREDENCIAL_DESCONHECIDA; IP_BLOQUEADO` | Aprovado |
| C10 | Link de convite já usado, tentado de novo | 401 | 401 | `CONVITE_INVALIDO` | Aprovado |
| C11 | Pedido direto à API, sem o segredo do BFF e com IP forjado: barrado, e a trilha guarda o IP real da conexão | 403 | 403 | `/api/empresas/8347/filiais 403` | Aprovado |
| C12 | Token inventado | 401 | 401 | `/api/empresas 401` | Aprovado |
| C26 | Acesso retirado: a sessão aberta da pessoa cai na hora | 204, depois 401 | 204, depois 401 | `/api/usuarios/6476/desativar 204; /api/empresas 401; VINCULO_DESATIVADO ADMINISTRADOR de USUARIO:6476 por USUARIO:6473` | Aprovado |
| C27 | Depois de sair, o token antigo não serve | 204, depois 401 | 204, depois 401 | `LOGOUT; /api/empresas 401` | Aprovado |

## Isolamento entre empresas

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C13 | Administrador da A pede a empresa B, uma pessoa da B e a lista de pessoas da B | 404, 404, 404 | 404, 404, 404 | `/api/empresas/8348 404; /api/pessoas/9944 404; /api/empresas/8348/pessoas 404` | Aprovado |
| C14 | Administrador da A tenta inativar uma pessoa da B e criar outra lá | 404, 404 | 404, 404 | `/api/pessoas/9944/inativar 404; /api/empresas/8348/pessoas 404` | Aprovado |
| C15 | A lista de empresas de cada administrador só traz a dele | A vê 1 (a sua); B vê 1 (a sua) | A vê 1 (a sua); B vê 1 (a sua) | `/api/empresas 200` | Aprovado |
| C16 | O administrador da plataforma cria empresas, mas não vê os dados delas | 404, 404 | 404, 404 | `/api/empresas/8347 404; /api/pessoas/9942 404` | Aprovado |
| C17 | Uma identidade, dois papéis: na A (operador) cadastra; na B (consulta) só lê | A: 201; B: lê 200, cadastra 403 | A: 201; B: lê 200, cadastra 403 | `EMPRESA_ESCOLHIDA; /api/empresas/8347/pessoas 201; /api/empresas/8348/pessoas 403` | Aprovado |
| C18 | Com a sessão na B, a mesma pessoa não alcança a A | 404 | 404 | `/api/pessoas/9942 404` | Aprovado |
| C33 | O cargo Atendente existe nas duas empresas: a liberação dada na A não vale na B, e o administrador da B não mexe no cargo da A | A: mascarado; B: oculto; mexer no da A: 404 | A: mascarado; B: oculto; mexer no da A: 404 | `/api/pessoas/9942 200; /api/pessoas/9944 200; /api/perfis/18030/permissoes 404`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |

## Papéis e permissões

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C19 | Consulta lê a pessoa com o documento mascarado | 200, mascarado | 200, mascarado | `/api/pessoas/9942 200` | Aprovado |
| C20 | Consulta tenta revelar o documento, cadastrar e listar usuários | 403, 403, 403 | 403, 403, 403 | `/api/pessoas/9942/documento 403; /api/empresas/8347/pessoas 403; /api/usuarios 403` | Aprovado |
| C21 | Administrador revela o documento, e a consulta fica registrada | 200, documento completo | 200, documento completo | `/api/pessoas/9942/documento 200` | Aprovado |
| C22 | Consulta tenta se promover a administrador | 403 | 403 | `/api/usuarios/6476/perfil 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C23 | A empresa não fica sem administrador: o único tenta se rebaixar | 422 | 422 | `/api/usuarios/6473/perfil 422`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C24 | Troca de cargo vale na hora, na mesma sessão (consulta vira operador e cadastra) | 204, depois 201 | 204, depois 201 | `/api/usuarios/6476/perfil 204; /api/empresas/8347/pessoas 201; PERFIL_TROCADO CONSULTA > OPERADOR de USUARIO:6476 por USUARIO:6473` | Aprovado |
| C25 | Promovido a administrador sem 2FA: a sessão de senha para de servir até ativá-lo | 204, depois 403 | 204, depois 403 | `/api/usuarios/6476/perfil 204; /api/empresas 403; PERFIL_TROCADO OPERADOR > ADMINISTRADOR de USUARIO:6476 por USUARIO:6473` | Aprovado |
| C29 | Cargo criado pela empresa (Atendente), só com o nome dos clientes: o documento não vem | 200, só o nome; documento oculto | 200, só o nome; documento oculto | `/api/pessoas/9942 200` | Aprovado |
| C30 | Atendente tenta chegar ao dado escondido por outro caminho: revelar o documento, abrir contatos e endereços, ordenar a lista pelo documento | 403, 403, 403, 400 | 403, 403, 403, 400 | `/api/pessoas/9942/documento 403; /api/pessoas/9942/contatos 403; /api/pessoas/9942/enderecos 403; /api/empresas/8347/pessoas 400` | Aprovado |
| C31 | Pessoa de um tipo que o cargo não alcança (fornecedor): não abre nem aparece na lista | 404; lista só com clientes | 404; lista só com clientes | `/api/pessoas/9943 404; /api/empresas/8347/pessoas 200` | Aprovado |
| C32 | Administrador libera o documento ao cargo Atendente: aparece na hora, na mesma sessão, e mascarado | antes oculto; 204; depois mascarado | antes oculto; 204; depois mascarado | `/api/perfis/18030/permissoes 204; /api/pessoas/9942 200; PERMISSAO_ADICIONADA ATENDENTE: PESSOA_DOCUMENTO_LER por USUARIO:6473` | Aprovado |
| C34 | Administrador libera ao cargo Sócio cuidar dos cargos: a sessão aberta do sócio para de servir até ele ativar o 2FA | 204; 403 sem o 2FA; 200 com ele | 204; 403 sem o 2FA; 200 com ele | `/api/perfis/18032/permissoes 204; /api/empresas 403; /api/auth/2fa/ativar 204; /api/perfis 200; PERMISSAO_ADICIONADA SOCIO: PERFIL_GERENCIAR por USUARIO:6473; TOTP_ATIVADO de USUARIO:6480` | Aprovado |
| C35 | Sócio cria um cargo que não pode mais do que o dele (Recepção) e o dá ao atendente | 201, 204 | 201, 204 | `/api/perfis 201; /api/usuarios/6478/perfil 204; PERFIL_CRIADO RECEPCAO por USUARIO:6480; PERFIL_TROCADO ATENDENTE > RECEPCAO de USUARIO:6478 por USUARIO:6480` | Aprovado |
| C36 | Sócio tenta virar administrador, promover o atendente a administrador e rebaixar o administrador | 403, 403, 403 | 403, 403, 403 | `/api/usuarios/6480/perfil 403; /api/usuarios/6478/perfil 403; /api/usuarios/6473/perfil 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C37 | Só o administrador dá ou tira a liberação: o sócio tenta dá-la a um cargo novo, dá-la à Recepção e mudar a do próprio cargo | 403, 403, 403 | 403, 403, 403 | `/api/perfis 403; /api/perfis/18033/permissoes 403; /api/perfis/18032/permissoes 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C38 | Sócio tenta dar o que ele mesmo não tem: ver o documento inteiro | 403 | 403 | `/api/perfis/18033/permissoes 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C39 | As liberações são separadas: quem só cuida dos cargos não tira o acesso de ninguém nem convida | 403, 403 | 403, 403 | `/api/usuarios/6478/desativar 403; /api/usuarios/convites-de-vinculo 403`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C40 | Administrador troca a liberação do sócio para a dos usuários: na mesma sessão, ele tira o acesso do atendente e já não cria cargo | 204; 204, 403 | 204; 204, 403 | `/api/perfis/18032/permissoes 204; /api/usuarios/6478/desativar 204; /api/perfis 403; PERMISSAO_ADICIONADA SOCIO: USUARIO_GERENCIAR por USUARIO:6473; PERMISSAO_REMOVIDA SOCIO: PERFIL_GERENCIAR por USUARIO:6473; VINCULO_DESATIVADO RECEPCAO de USUARIO:6478 por USUARIO:6480`; a tentativa não deixou mudança no `LOG_PERMISSAO` | Aprovado |
| C41 | Administrador tira a liberação: vale na hora, com o sócio logado | 204, depois 403 | 204, depois 403 | `/api/perfis/18032/permissoes 204; /api/usuarios 403; PERMISSAO_REMOVIDA SOCIO: USUARIO_GERENCIAR por USUARIO:6473` | Aprovado |

## Integridade da trilha

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C28 | A corrente de hash dos três logs (alterações, segurança e permissões) está íntegra depois de tudo | 0, 0, 0 quebras | 0, 0, 0 quebras | `V_LOG_ALTERACAO_QUEBRAS; V_LOG_SEGURANCA_QUEBRAS; V_LOG_PERMISSAO_QUEBRAS` | Aprovado |
