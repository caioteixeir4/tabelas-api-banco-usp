# Resultado da avaliação por cenários

Gerado por `scripts/avaliar-cenarios.ps1` em 29/12/2026 02:30, no ambiente TESTE_DEV, rodada `AVAL356683`. **28 de 28 cenários aprovados.**

Um cenário só é aprovado quando a resposta foi a esperada **e** o registro esperado está na trilha de auditoria. O método, os critérios e os limites estão em [`avaliacao.md`](../../../avaliacao.md); as linhas da trilha, em [`trilha.csv`](trilha.csv).

| Critério | Cenários | Aprovados |
|---|---|---|
| Concessão de acesso autorizado | 3 | 3 |
| Bloqueio de acesso indevido | 11 | 11 |
| Isolamento entre empresas | 6 | 6 |
| Papéis e permissões | 7 | 7 |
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
| C11 | Pedido direto à API, sem o segredo do BFF e com IP forjado: barrado, e a trilha guarda o IP real da conexão | 403 | 403 | `/api/empresas/5630/filiais 403` | Aprovado |
| C12 | Token inventado | 401 | 401 | `/api/empresas 401` | Aprovado |
| C26 | Acesso retirado: a sessão aberta da pessoa cai na hora | 204, depois 401 | 204, depois 401 | `/api/usuarios/3722/desativar 204; /api/empresas 401; VINCULO_DESATIVADO` | Aprovado |
| C27 | Depois de sair, o token antigo não serve | 204, depois 401 | 204, depois 401 | `LOGOUT; /api/empresas 401` | Aprovado |

## Isolamento entre empresas

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C13 | Administrador da A pede a empresa B, uma pessoa da B e a lista de pessoas da B | 404, 404, 404 | 404, 404, 404 | `/api/empresas/5631 404; /api/pessoas/5962 404; /api/empresas/5631/pessoas 404` | Aprovado |
| C14 | Administrador da A tenta inativar uma pessoa da B e criar outra lá | 404, 404 | 404, 404 | `/api/pessoas/5962/inativar 404; /api/empresas/5631/pessoas 404` | Aprovado |
| C15 | A lista de empresas de cada administrador só traz a dele | A vê 1 (a sua); B vê 1 (a sua) | A vê 1 (a sua); B vê 1 (a sua) | `/api/empresas 200` | Aprovado |
| C16 | O administrador da plataforma cria empresas, mas não vê os dados delas | 404, 404 | 404, 404 | `/api/empresas/5630 404; /api/pessoas/5961 404` | Aprovado |
| C17 | Uma identidade, dois papéis: na A (operador) cadastra; na B (consulta) só lê | A: 201; B: lê 200, cadastra 403 | A: 201; B: lê 200, cadastra 403 | `EMPRESA_ESCOLHIDA; /api/empresas/5630/pessoas 201; /api/empresas/5631/pessoas 403` | Aprovado |
| C18 | Com a sessão na B, a mesma pessoa não alcança a A | 404 | 404 | `/api/pessoas/5961 404` | Aprovado |

## Papéis e permissões

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C19 | Consulta lê a pessoa com o documento mascarado | 200, mascarado | 200, mascarado | `/api/pessoas/5961 200` | Aprovado |
| C20 | Consulta tenta revelar o documento, cadastrar e listar usuários | 403, 403, 403 | 403, 403, 403 | `/api/pessoas/5961/documento 403; /api/empresas/5630/pessoas 403; /api/usuarios 403` | Aprovado |
| C21 | Administrador revela o documento, e a consulta fica registrada | 200, documento completo | 200, documento completo | `/api/pessoas/5961/documento 200` | Aprovado |
| C22 | Consulta tenta se promover a administrador | 403 | 403 | `/api/usuarios/3722/perfil 403` | Aprovado |
| C23 | A empresa não fica sem administrador: o único tenta se rebaixar | 422 | 422 | `/api/usuarios/3719/perfil 422` | Aprovado |
| C24 | Troca de cargo vale na hora, na mesma sessão (consulta vira operador e cadastra) | 204, depois 201 | 204, depois 201 | `/api/usuarios/3722/perfil 204; /api/empresas/5630/pessoas 201; PERFIL_TROCADO` | Aprovado |
| C25 | Promovido a administrador sem 2FA: a sessão de senha para de servir até ativá-lo | 204, depois 403 | 204, depois 403 | `/api/usuarios/3722/perfil 204; /api/empresas 403` | Aprovado |

## Integridade da trilha

| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |
|---|---|---|---|---|---|
| C28 | A corrente de hash dos três logs (alterações, segurança e permissões) está íntegra depois de tudo | 0, 0, 0 quebras | 0, 0, 0 quebras | `V_LOG_ALTERACAO_QUEBRAS; V_LOG_SEGURANCA_QUEBRAS; V_LOG_PERMISSAO_QUEBRAS` | Aprovado |
