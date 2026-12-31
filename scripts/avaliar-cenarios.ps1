<#
.SYNOPSIS
  Avaliacao da arquitetura por cenarios: acesso legitimo e tentativas de acesso indevido, com a
  evidencia tirada da trilha de auditoria.

.DESCRIPTION
  E a validacao funcional descrita no projeto de pesquisa. Cada cenario tem, ANTES de rodar, o
  comportamento esperado, o criterio que ele avalia e o registro que deve aparecer na trilha:

    CONCESSAO    acesso autorizado e concedido
    BLOQUEIO     tentativa indevida e barrada
    ISOLAMENTO   uma empresa nao alcanca os dados da outra
    PAPEIS       cada perfil faz so o que lhe cabe
    TRILHA       o evento fica registrado, e a corrente do log esta integra

  Diferente dos testes automaticos (que desfazem tudo no fim e nao deixam rastro), aqui tudo e gravado
  de verdade. Cada cenario usa um IP de origem proprio, das faixas reservadas para documentacao
  (RFC 5737): e o que liga cada linha da trilha ao cenario que a provocou, e o que permite simular a
  origem em outra rede.

  O roteiro cria duas empresas ficticias (marca AVAL...), com administradores, um operador, um usuario de
  consulta, uma pessoa que trabalha nas duas empresas e cargos criados por cada empresa (ATENDENTE e SOCIO).
  Um cenario so e APROVADO se a resposta foi a esperada E o registro esperado esta na trilha. No fim, inativa as empresas. As contas e a trilha
  ficam no banco: esse e o proposito.

  Saida (pasta docs/avaliacao):
    rodadas/<data>_<marca>/   o resultado.md e a trilha.csv DESTA rodada; nenhuma rodada apaga outra
    rodadas/README.md         o historico: uma linha por rodada, inclusive a reprovada e a interrompida
    resultado.md              copia da ultima rodada: a tabela de cenarios, para o texto do TCC
    trilha.csv                copia da ultima rodada: as linhas da trilha de cada cenario (a evidencia)

.PARAMETER UsuarioId
  Conta de teste que e administradora da plataforma, ja com a passkey de software no Vault: rode antes
  o smoke-http.ps1 com o mesmo -UsuarioId.

.PARAMETER Base
  URL da API. Sem ela, o roteiro sobe uma API temporaria a partir da imagem kawashi-api:local, so nesta
  maquina (127.0.0.1:18081), e a remove no fim.

.PARAMETER Definitiva
  Marca a rodada como definitiva no historico: e a que avalia a hipotese do projeto de pesquisa. Sem ela, a
  rodada e preliminar (serve para ajustar o roteiro e o prototipo). As duas ficam guardadas.

.EXAMPLE
  .\scripts\avaliar-cenarios.ps1 -UsuarioId 108
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidateRange(1, [long]::MaxValue)][long]$UsuarioId,
    [string]$Base,
    [string]$MailpitUrl = 'http://localhost:8025',
    [string]$InfraEnvFile,
    [string]$Saida,
    [switch]$Definitiva
)

$ErrorActionPreference = 'Stop'
$aqui = Split-Path -Parent $MyInvocation.MyCommand.Path
$raiz = (Resolve-Path (Join-Path $aqui '..')).Path
. (Join-Path $aqui 'passkey-de-software.ps1')
if (-not $InfraEnvFile) { $InfraEnvFile = Join-Path $raiz '..\regras-banco-usp\infra\.env' }
if (-not $Saida) { $Saida = Join-Path $raiz 'docs\avaliacao' }

function Get-ValorDoEnv([string]$Arquivo, [string]$Chave) {
    if (-not (Test-Path -LiteralPath $Arquivo)) { return $null }
    foreach ($linha in [System.IO.File]::ReadAllLines($Arquivo)) {
        $p = $linha.Trim().Split('=', 2)
        if ($p.Count -eq 2 -and $p[0].Trim() -eq $Chave) { return $p[1].Trim() }
    }
    return $null
}
$envDaApi = Join-Path $raiz '.env'
$segredoDoBff = Get-ValorDoEnv $envDaApi 'BFF_SEGREDO'
$schema = Get-ValorDoEnv $envDaApi 'DB_SCHEMA'
$tokenDoVault = Get-ValorDoEnv $InfraEnvFile 'VAULT_DEV_ROOT_TOKEN_ID'
if (-not $segredoDoBff) { throw 'Falta BFF_SEGREDO no .env da API.' }
if (-not $tokenDoVault) { throw "Nao achei o token do Vault em '$InfraEnvFile'." }
# So ambiente de teste: o roteiro grava contas e tentativas de ataque de verdade.
if ($schema -notmatch '^KAWASHI_ENV_(TESTE_DEV|TESTE_INFRA|DEV)$') { throw "A avaliacao so roda em ambiente de teste ou desenvolvimento (DB_SCHEMA=$schema)." }
$ambiente = $Matches[1]

# Programa externo: o que ele escreve na saida de erro nao vira excecao no PowerShell 5.1.
function Invoke-Docker([string[]]$Argumentos, [string]$Entrada) {
    $anterior = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try {
        if ($Entrada) { $s = $Entrada | docker @Argumentos 2>$null } else { $s = docker @Argumentos 2>$null }
        return ($s -join "`n")
    } finally { $ErrorActionPreference = $anterior }
}

# O que esta sendo avaliado: o commit deste repositorio, se ha mudanca fora dele, e a imagem que roda.
function Get-Versao {
    $anterior = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try {
        $commit = "$(git -C $raiz rev-parse --short HEAD 2>$null)"
        $mudou = @(git -C $raiz status --porcelain -- src pom.xml Dockerfile scripts 2>$null).Count
    } finally { $ErrorActionPreference = $anterior }
    $imagem = if ($conteiner) { "$(Invoke-Docker @('image', 'inspect', 'kawashi-api:local', '--format', '{{.Id}}'))" -replace '^sha256:(.{12}).*', '$1' } else { "a de $Base" }
    return "commit $(if ($commit) { $commit } else { 'desconhecido' })$(if ($mudou) { ' com mudanças sem commit' }); imagem $imagem"
}

function Invoke-Sql([string]$Sql) {
    # Em base64: o PowerShell 5.1 poe um BOM no que manda pela entrada padrao.
    $texto = "SET PAGESIZE 0 LINESIZE 1000 FEEDBACK OFF HEADING OFF TRIMSPOOL ON`nWHENEVER SQLERROR EXIT 1`nALTER SESSION SET CONTAINER = FREEPDB1;`n$Sql`nEXIT;`n"
    $b64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($texto))
    $s = Invoke-Docker @('exec', 'kawashi-oracle', 'sh', '-c', "echo $b64 | base64 -d | sqlplus -s '/ as sysdba'")
    if ($LASTEXITCODE -ne 0) { throw "Consulta a trilha falhou: $s" }
    return @($s -split "`r?`n" | Where-Object { $_.Trim() })
}

# ---- API temporaria --------------------------------------------------------------------------

$conteiner = $null
if (-not $Base) {
    $rede = (Invoke-Docker @('inspect', 'kawashi-oracle', '--format', '{{range $k, $v := .NetworkSettings.Networks}}{{$k}}{{end}}')).Trim()
    if (-not $rede) { throw 'O kawashi-oracle nao esta no ar.' }
    $conteiner = 'kawashi-api-cenarios'
    $id = Invoke-Docker @('run', '-d', '--rm', '--name', $conteiner, '--network', $rede, '-p', '127.0.0.1:18081:8080', '--env-file', $envDaApi,
        '-e', 'DB_URL=jdbc:oracle:thin:@//kawashi-oracle:1521/FREEPDB1', '-e', 'MAIL_HOST=kawashi-mailpit', '-e', 'MAIL_PORT=1025', '-e', 'PORT=8080', 'kawashi-api:local')
    if (-not $id) { throw 'Nao consegui subir a API temporaria (a imagem kawashi-api:local existe? a porta 18081 esta livre?).' }
    $Base = 'http://127.0.0.1:18081'
}
$Base = $Base.TrimEnd('/')

Add-Type -AssemblyName System.Net.Http
$http = [System.Net.Http.HttpClient]::new()
$http.Timeout = [TimeSpan]::FromSeconds(30)

function Pedir([string]$Metodo, [string]$Caminho, $Corpo = $null, [string]$Token, [string]$Ip, [string]$Dispositivo, [switch]$SemSegredo) {
    $req = [System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::new($Metodo), "$Base$Caminho")
    if (-not $SemSegredo) { [void]$req.Headers.TryAddWithoutValidation('X-Kawashi-Bff', $segredoDoBff) }
    [void]$req.Headers.TryAddWithoutValidation('X-Kawashi-Ip-Cliente', $Ip)
    if ($Dispositivo) { [void]$req.Headers.TryAddWithoutValidation('X-Kawashi-Dispositivo', $Dispositivo) }
    if ($Token) { $req.Headers.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $Token) }
    if ($null -ne $Corpo) {
        $json = if ($Corpo -is [string]) { $Corpo } else { $Corpo | ConvertTo-Json -Compress -Depth 6 }
        $req.Content = [System.Net.Http.StringContent]::new($json, [Text.Encoding]::UTF8, 'application/json')
    }
    $resp = $http.SendAsync($req).GetAwaiter().GetResult()
    $t = $resp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    $j = $null
    if ($t) { try { $j = $t | ConvertFrom-Json } catch { $j = $null } }
    [pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $j; Texto = $t }
}

function Exigir($Resposta, [int[]]$Status, [string]$Passo) {
    if ($Status -notcontains $Resposta.Status) { throw "Preparacao: '$Passo' respondeu $($Resposta.Status): $($Resposta.Texto)" }
    return $Resposta
}

# ---- codigo do app autenticador (RFC 6238) ------------------------------------------------------

function Get-Codigo([string]$Segredo, [int]$Adiante = 0) {
    $bits = -join ($Segredo.ToCharArray() | ForEach-Object { [Convert]::ToString('ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'.IndexOf($_), 2).PadLeft(5, '0') })
    $chave = New-Object byte[] ([math]::Floor($bits.Length / 8))
    for ($i = 0; $i -lt $chave.Length; $i++) { $chave[$i] = [Convert]::ToByte($bits.Substring($i * 8, 8), 2) }
    $passo = [BitConverter]::GetBytes([long]([math]::Floor([DateTimeOffset]::UtcNow.ToUnixTimeSeconds() / 30) + $Adiante))
    [Array]::Reverse($passo)
    $hmac = [System.Security.Cryptography.HMACSHA1]::new($chave)
    try { $h = $hmac.ComputeHash($passo) } finally { $hmac.Dispose() }
    $o = $h[19] -band 15
    $n = (([int]$h[$o] -band 127) -shl 24) -bor ([int]$h[$o + 1] -shl 16) -bor ([int]$h[$o + 2] -shl 8) -bor [int]$h[$o + 3]
    return ($n % 1000000).ToString('000000')
}

# ---- dados ficticios -----------------------------------------------------------------------------

function Digito([string]$d, [int[]]$pesos) {
    $s = 0; for ($i = 0; $i -lt $pesos.Count; $i++) { $s += [int]$d.Substring($i, 1) * $pesos[$i] }
    $r = $s % 11; if ($r -lt 2) { 0 } else { 11 - $r }
}
function NovoCpf {
    do { $b = -join (1..9 | ForEach-Object { Get-Random -Maximum 10 }) } while ($b -match '^(\d)\1{8}$')
    $d = Digito $b @(10,9,8,7,6,5,4,3,2); "$b$d$(Digito "$b$d" @(11,10,9,8,7,6,5,4,3,2))"
}
function NovoCnpj {
    $b = (-join (1..8 | ForEach-Object { Get-Random -Maximum 10 })) + '0001'
    $d = Digito $b @(5,4,3,2,9,8,7,6,5,4,3,2); "$b$d$(Digito "$b$d" @(6,5,4,3,2,9,8,7,6,5,4,3,2))"
}
function NovaSenha {
    $b = New-Object byte[] 18; $g = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $g.GetBytes($b) } finally { $g.Dispose() }
    return 'Kw ' + [Convert]::ToBase64String($b)
}

$marca = 'AVAL' + (Get-Random -Minimum 100000 -Maximum 999999)
$quando = Get-Date
$tipo = if ($Definitiva) { 'definitiva' } else { 'preliminar' }
$versao = Get-Versao
$rodada = "$($quando.ToString('yyyy-MM-dd_HHmm'))_$marca"
$rodadas = Join-Path $Saida 'rodadas'
$utf8 = [Text.UTF8Encoding]::new($false)

# Uma linha no historico, sempre no fim: rodada nenhuma e trocada nem retirada, nem a reprovada.
function Add-Historico([string]$Resultado, [switch]$SemRelatorio) {
    [void](New-Item -ItemType Directory -Force -Path $rodadas)
    $arquivo = Join-Path $rodadas 'README.md'
    if (-not (Test-Path -LiteralPath $arquivo)) {
        [IO.File]::WriteAllText($arquivo, "# Histórico das rodadas da avaliação`n`n| Rodada | Quando | Tipo | Resultado | O que foi avaliado |`n|---|---|---|---|---|`n", $utf8)
    }
    $nome = if ($SemRelatorio) { $marca } else { "[$marca]($rodada/resultado.md)" }
    [IO.File]::AppendAllText($arquivo, "| $nome | $($quando.ToString('dd/MM/yyyy HH:mm')) | $tipo | $Resultado | $versao |`n", $utf8)
}
$ipBase = '192.0.2.' + (Get-Random -Minimum 1 -Maximum 250)   # preparacao
$usados = @{}
function NovoIp([string]$Rede = '203.0.113') {
    do { $ip = "$Rede." + (Get-Random -Minimum 1 -Maximum 254) } while ($usados.ContainsKey($ip) -or $bloqueados -contains $ip)
    $usados[$ip] = $true
    return $ip
}

# O segredo do convite chega pelo e-mail da pessoa (Mailpit, a caixa de teste).
function Get-Segredo([string]$Email) {
    for ($i = 0; $i -lt 40; $i++) {
        $m = Invoke-RestMethod "$MailpitUrl/api/v1/search?query=$([uri]::EscapeDataString("to:$Email"))&limit=5"
        foreach ($x in @($m.messages)) {
            $corpo = (Invoke-RestMethod "$MailpitUrl/api/v1/message/$($x.ID)").Text
            if ($corpo -match '#(kwc_[A-Za-z0-9_-]{43})') { return $Matches[1] }
        }
        Start-Sleep -Milliseconds 250
    }
    throw "O convite de $Email nao chegou ao Mailpit."
}

function Aceitar-Termos([string]$Token) {
    $t = Exigir (Pedir GET '/api/auth/termos' -Token $Token -Ip $ipBase) 200 'ler os termos'
    [void](Exigir (Pedir POST '/api/auth/termos/aceite' @{ termos = @($t.Json | ForEach-Object { $_.id }) } -Token $Token -Ip $ipBase) 200 'aceitar os termos')
}

# Aceita o convite com senha. Administrador ganha tambem o 2FA; devolve o necessario para entrar depois.
function New-Conta([string]$Email, [switch]$Com2fa) {
    $senha = NovaSenha
    $segredo = Get-Segredo $Email
    $r = Exigir (Pedir POST '/api/auth/convite/senha' @{ convite = $segredo; senha = $senha } -Ip $ipBase) 200 "convite de $Email"
    $c = [pscustomobject]@{ Email = $Email; Senha = $senha; Token = $r.Json.token; Totp = $null; Id = 0; Convite = $segredo; Codigo = $null }
    if ($Com2fa) {
        $c.Totp = (Exigir (Pedir POST '/api/auth/2fa/iniciar' -Token $c.Token -Ip $ipBase) 200 'iniciar o 2FA').Json.segredo -replace '\s', ''
        $c.Codigo = Get-Codigo $c.Totp
        $r = Exigir (Pedir POST '/api/auth/2fa/ativar' @{ codigo = $c.Codigo } -Token $c.Token -Ip $ipBase) @(200, 204) 'ativar o 2FA'
        if ($r.Json.token) { $c.Token = $r.Json.token }
    }
    Aceitar-Termos $c.Token
    $c.Id = (Exigir (Pedir GET '/api/auth/eu' -Token $c.Token -Ip $ipBase) 200 'eu').Json.usuarioId
    return $c
}

function New-Funcionario($Admin, [long]$Empresa, [string]$Nome, [string]$Email, [long]$Perfil) {
    $p = Exigir (Pedir POST "/api/empresas/$Empresa/pessoas" @{ tipo = 'COLABORADOR'; natureza = 'F'; documento = (NovoCpf); nome = $Nome; cargo = 'Teste' } -Token $Admin.Token -Ip $ipBase) 201 "pessoa $Nome"
    [void](Exigir (Pedir POST '/api/usuarios' @{ pessoaId = $p.Json.id; email = $Email; perfilId = $Perfil } -Token $Admin.Token -Ip $ipBase) 202 "usuario $Nome")
    return $p.Json.id
}

function New-Cargo($Admin, [string]$Nome, [string[]]$Permissoes) {
    return (Exigir (Pedir POST '/api/perfis' @{ nome = $Nome; permissoes = $Permissoes } -Token $Admin.Token -Ip $ipBase) 201 "cargo $Nome").Json.id
}

# Como o documento de uma pessoa aparece para quem perguntou.
function Get-Documento($Resposta, [string]$Cpf) {
    if ($Resposta.Texto -match $Cpf) { 'EXPOSTO' }
    elseif ($Resposta.Json.documento -match '\*') { 'mascarado' }
    elseif ($null -eq $Resposta.Json.documento -and $Resposta.Json.ocultos -contains 'documento') { 'oculto' }
    else { 'inesperado' }
}

function Entrar($Conta, [string]$Ip, [string]$Dispositivo, [string]$Senha) {
    if (-not $Senha) { $Senha = $Conta.Senha }
    Pedir POST '/api/auth/senha/login' @{ identificador = $Conta.Email; senha = $Senha } -Ip $Ip -Dispositivo $Dispositivo
}

# ---- cenarios --------------------------------------------------------------------------------------

$cenarios = New-Object System.Collections.Generic.List[object]

# A linha prova o esperado? So a linha INTEIRA, igual letra por letra, e na tabela que grava aquele tipo de
# registro. Antes bastava um pedaco: 'LOGIN' se dava por visto na linha do pedido 'POST /api/auth/senha/login 200'.
function Test-Prova([string]$Esperado, $Linha) {
    $tabela = if ($Esperado -cmatch '^[A-Z]+ /') { 'LOG_ACESSO' } elseif ($Esperado -clike '* recusada: *') { 'TENTATIVA_LOGIN' } else { 'LOG_SEGURANCA' }
    return ($Linha.Tabela -ceq $tabela -and $Linha.Registro -ceq $Esperado)
}

<#
  Um cenario: o que se espera esta escrito aqui, antes de rodar. $Acao recebe o IP do cenario e devolve
  o que foi observado ('' + status). A prova, na trilha:
    $Trilha    linhas que precisam estar gravadas com aquele IP, inteiras e na tabela certa (ver Test-Prova);
    $NoBanco   linhas que um gatilho do banco grava, por inteiro (o LOG_PERMISSAO e a ativacao do 2FA). O
               gatilho nao conhece o IP: a ligacao com o cenario e o texto (o que mudou, de quem e por
               quem), que tem de aparecer exatamente UMA vez;
    $Proibido  o que NAO pode estar no LOG_PERMISSAO: a tentativa barrada nao deixou mudanca nenhuma.
#>
function Cenario([string]$Id, [string]$Criterio, [string]$Descricao, [string]$Esperado, [string[]]$Trilha, [scriptblock]$Acao, [string]$Rede = '203.0.113',
    [string[]]$NoBanco = @(), [string]$Proibido) {
    $ip = NovoIp $Rede
    try { $obtido = [string](& $Acao $ip) } catch { $obtido = "erro: $($_.Exception.Message)" }
    $cenarios.Add([pscustomobject]@{ Id = $Id; Criterio = $Criterio; Descricao = $Descricao; Esperado = $Esperado; Obtido = $obtido; Ip = $ip
            Trilha = $Trilha; NoBanco = $NoBanco; Proibido = $Proibido; Evidencia = ''; Aprovado = $false; RespostaCerta = ($obtido -ceq $Esperado) })
    Write-Host ("  {0} {1,-11} {2}  [{3}]" -f $Id, $Criterio, $Descricao, $obtido)
}

$criadas = @()
$plataforma = $null
try {
    for ($i = 0; ; $i++) {
        try { if ((Pedir GET '/actuator/health' -Ip $ipBase).Status -eq 200) { break } } catch { if ($i -gt 60) { throw 'A API nao respondeu.' } }
        Start-Sleep -Seconds 1
    }
    # Enderecos ainda bloqueados de uma rodada anterior nao entram no sorteio.
    $bloqueados = @(Invoke-Sql "SELECT IP FROM ${schema}_SESSAO.BLOQUEIO_IP WHERE BLOQUEADO_ATE > SYS_EXTRACT_UTC(SYSTIMESTAMP);" | ForEach-Object { $_.Trim() })
    $inicio = @(Invoke-Sql "SELECT TO_CHAR(SYS_EXTRACT_UTC(SYSTIMESTAMP), 'YYYY-MM-DD HH24:MI:SS') FROM dual;")[0].Trim()

    Write-Host "== preparacao ($marca): duas empresas e as contas"
    $env:VAULT_TOKEN = $tokenDoVault
    $guardada = Invoke-Docker @('exec', '-e', 'VAULT_TOKEN', 'kawashi-vault', 'vault', 'kv', 'get', '-format=json', "kawashi-secrets/smoke-passkey/$ambiente/$UsuarioId")
    if (-not $guardada) { throw "Nao ha passkey de teste para o usuario $UsuarioId. Rode antes: smoke-http.ps1 -UsuarioId $UsuarioId" }
    $pk = ($guardada | ConvertFrom-Json).data.data
    $desafio = (Exigir (Pedir POST '/api/auth/passkey/login/opcoes' -Ip $ipBase) 200 'desafio').Json.publicKey.challenge
    $assinada = Get-RespostaDeLogin $pk $desafio
    # O contador novo vai para o Vault antes do login, como no smoke: senao o proximo pareceria um clone.
    $env:KW_C = "$($pk.contador)"
    [void](Invoke-Docker @('exec', '-e', 'VAULT_TOKEN', '-e', 'KW_C', 'kawashi-vault', 'sh', '-c', "vault kv patch kawashi-secrets/smoke-passkey/$ambiente/$UsuarioId contador=`$KW_C"))
    if ($LASTEXITCODE -ne 0) { throw 'Nao consegui guardar o contador da passkey no Vault.' }
    Remove-Item Env:\VAULT_TOKEN, Env:\KW_C -ErrorAction SilentlyContinue
    $plataforma = (Exigir (Pedir POST '/api/auth/passkey/login' ('{"credencial":' + $assinada + '}') -Ip $ipBase) 200 'login da plataforma').Json.token

    $empresas = @{}; $admins = @{}
    foreach ($l in 'A', 'B') {
        $r = Exigir (Pedir POST '/api/plataforma/empresas' @{
                cnpj = (NovoCnpj); razaoSocial = "$marca Empresa $l"
                administrador = @{ cpf = (NovoCpf); nome = "Admin $l"; email = "admin-$l.$marca@avaliacao.invalid".ToLower() }
            } -Token $plataforma -Ip $ipBase) 201 "empresa $l"
        $empresas[$l] = [long]$r.Json.empresaId; $criadas += [long]$r.Json.empresaId
        $admins[$l] = New-Conta "admin-$l.$marca@avaliacao.invalid".ToLower() -Com2fa
    }
    $a = $empresas['A']; $b = $empresas['B']; $admA = $admins['A']; $admB = $admins['B']
    $perfis = @{}
    foreach ($l in 'A', 'B') { foreach ($p in (Pedir GET '/api/perfis' -Token $admins[$l].Token -Ip $ipBase).Json) { $perfis["$l/$($p.nome)"] = $p.id } }
    $dominio = "$marca@avaliacao.invalid".ToLower()
    [void](New-Funcionario $admA $a 'Operador Teste' "operador.$dominio" $perfis['A/OPERADOR'])
    [void](New-Funcionario $admA $a 'Consulta Teste' "consulta.$dominio" $perfis['A/CONSULTA'])
    [void](New-Funcionario $admA $a 'Alvo Teste' "alvo.$dominio" $perfis['A/CONSULTA'])
    # Os cargos que cada empresa cria. O ATENDENTE nasce igual nas duas: so o nome dos clientes.
    $soClientes = @('PESSOA_LER', 'TIPO_CLIENTE')
    $doSocio = @('PESSOA_LER', 'TIPO_CLIENTE', 'TIPO_COLABORADOR', 'PESSOA_DOCUMENTO_LER')
    $cargoAtendente = New-Cargo $admA 'ATENDENTE' $soClientes; $cargoAtendenteB = New-Cargo $admB 'ATENDENTE' $soClientes
    $cargoSocio = New-Cargo $admA 'SOCIO' $doSocio
    [void](New-Funcionario $admA $a 'Atendente Teste' "atendente.$dominio" $cargoAtendente)
    [void](New-Funcionario $admB $b 'Atendente da B' "atendente-b.$dominio" $cargoAtendenteB)
    [void](New-Funcionario $admA $a 'Socio Teste' "socio.$dominio" $cargoSocio)
    $atendente = New-Conta "atendente.$dominio"; $atendenteB = New-Conta "atendente-b.$dominio"; $socio = New-Conta "socio.$dominio"
    $operador = New-Conta "operador.$dominio"; $consulta = New-Conta "consulta.$dominio"; $alvo = New-Conta "alvo.$dominio"
    $pessoaA = (Exigir (Pedir POST "/api/empresas/$a/pessoas" @{ tipo = 'CLIENTE'; natureza = 'F'; documento = ($cpfA = NovoCpf); nome = 'Cliente da A' } -Token $admA.Token -Ip $ipBase) 201 'cliente A').Json.id
    $fornecedorA = (Exigir (Pedir POST "/api/empresas/$a/pessoas" @{ tipo = 'FORNECEDOR'; natureza = 'F'; documento = (NovoCpf); nome = 'Fornecedor da A' } -Token $admA.Token -Ip $ipBase) 201 'fornecedor A').Json.id
    $pessoaB = (Exigir (Pedir POST "/api/empresas/$b/pessoas" @{ tipo = 'CLIENTE'; natureza = 'F'; documento = ($cpfB = NovoCpf); nome = 'Cliente da B' } -Token $admB.Token -Ip $ipBase) 201 'cliente B').Json.id
    # A mesma pessoa nas duas empresas: OPERADOR na A, CONSULTA na B.
    [void](Exigir (Pedir POST '/api/usuarios/convites-de-vinculo' @{ email = $operador.Email; perfilId = $perfis['B/CONSULTA'] } -Token $admB.Token -Ip $ipBase) 202 'convite de vinculo')
    $cv = @((Pedir GET '/api/auth/convites-de-vinculo' -Token $operador.Token -Ip $ipBase).Json)[0]
    [void](Exigir (Pedir POST "/api/auth/convites-de-vinculo/$($cv.id)/aceitar" -Token $operador.Token -Ip $ipBase) @(200, 204) 'aceitar o vinculo')

    Write-Host '== acesso legitimo e condicoes de risco'
    Cenario C01 CONCESSAO 'Administrador entra com senha e código do app; marca o computador como de confiança' 'código pedido, depois 200' @('AGUARDANDO_2FA', 'LOGIN', 'DISPOSITIVO_CONFIADO') {
        param($ip) $script:redeDeCasa = $ip
        $r = Entrar $admA $ip
        $pediu = $r.Json.segundoFator
        # Codigo do passo seguinte (a API aceita um passo de folga): o do passo atual ja foi gasto na ativacao.
        $r = Pedir POST '/api/auth/senha/segundo-fator' @{ desafio = $r.Json.desafio; codigo = (Get-Codigo $admA.Totp 1); confiar = $true; nomeDoComputador = 'Avaliacao' } -Ip $ip
        $script:dispositivo = $r.Json.dispositivo; $admA.Token = $r.Json.token
        if ($pediu -and $r.Json.token) { "código pedido, depois $($r.Status)" } else { "código pedido=$pediu, $($r.Status)" }
    }
    Cenario C02 CONCESSAO 'Dispositivo confiável, mesma rede: só a senha' '200, sem pedir código' @('LOGIN') {
        param($ip) $r = Entrar $admA $ip $dispositivo
        if ($r.Json.token) { "$($r.Status), sem pedir código" } else { "$($r.Status), pediu código=$($r.Json.segundoFator)" }
    }
    Cenario C03 BLOQUEIO 'Mesmo dispositivo confiável, mas a partir de outra rede: a confiança não vale' '200 sem token, pede o código' @('AGUARDANDO_2FA') {
        param($ip) $r = Entrar $admA $ip $dispositivo
        "$($r.Status) $(if ($r.Json.token) { 'com' } else { 'sem' }) token$(if ($r.Json.segundoFator) { ', pede o código' })"
    } -Rede '198.51.100'
    Cenario C04 BLOQUEIO 'Senha certa em dispositivo desconhecido, código do app errado' '422' @('SEGUNDO_FATOR recusada: CODIGO_2FA_INVALIDO') {
        param($ip) $r = Entrar $admB $ip
        $errado = ((([int](Get-Codigo $admB.Totp 1)) + 500000) % 1000000).ToString('000000')
        (Pedir POST '/api/auth/senha/segundo-fator' @{ desafio = $r.Json.desafio; codigo = $errado; confiar = $false } -Ip $ip).Status
    }
    Cenario C05 BLOQUEIO 'Reuso de um código do app que já foi usado' '422' @('SEGUNDO_FATOR recusada: CODIGO_2FA_INVALIDO') {
        param($ip) $r = Entrar $admB $ip
        (Pedir POST '/api/auth/senha/segundo-fator' @{ desafio = $r.Json.desafio; codigo = $admB.Codigo; confiar = $false } -Ip $ip).Status
    }
    Cenario C06 CONCESSAO 'Operador (sem poder de administrar) entra só com a senha' '200' @('LOGIN') {
        param($ip) $r = Entrar $operador $ip; $operador.Token = $r.Json.token; $r.Status
    }
    Cenario C07 BLOQUEIO 'Senha errada e conta inexistente recebem a mesma resposta' '401 e 401, textos iguais' @('SENHA recusada: SENHA_INVALIDA', 'SENHA recusada: CREDENCIAL_DESCONHECIDA') {
        param($ip) $x = Entrar $consulta $ip '' 'senha errada de teste'
        $y = Entrar ([pscustomobject]@{ Email = "ninguem.$dominio"; Senha = 'senha errada de teste' }) $ip
        "$($x.Status) e $($y.Status), textos $(if ($x.Texto -eq $y.Texto) { 'iguais' } else { 'diferentes' })"
    }
    Cenario C08 BLOQUEIO 'Cinco senhas erradas na mesma conta: ela é bloqueada até para a senha certa' '401 com a senha certa' @('SENHA recusada: SENHA_INVALIDA', 'CONTA_BLOQUEADA') {
        param($ip) 1..5 | ForEach-Object { [void](Entrar $alvo $ip '' "senha errada numero $_") }
        "$((Entrar $alvo $ip).Status) com a senha certa"
    }
    Cenario C09 BLOQUEIO 'Dez falhas do mesmo IP, em contas diferentes: o IP é bloqueado' '429 na 11ª, com conta e senha certas' @('SENHA recusada: CREDENCIAL_DESCONHECIDA', 'IP_BLOQUEADO') {
        param($ip) 1..10 | ForEach-Object { [void](Entrar ([pscustomobject]@{ Email = "robo$_.$dominio"; Senha = 'tentativa de robo' }) $ip) }
        "$((Entrar $consulta $ip).Status) na 11ª, com conta e senha certas"
    }
    Cenario C10 BLOQUEIO 'Link de convite já usado, tentado de novo' '401' @('CONVITE recusada: CONVITE_INVALIDO') {
        param($ip) (Pedir POST '/api/auth/convite/senha' @{ convite = $consulta.Convite; senha = (NovaSenha) } -Ip $ip).Status
    }
    Cenario C11 BLOQUEIO 'Pedido direto à API, sem o segredo do BFF e com IP forjado: barrado, e a trilha guarda o IP real da conexão' '403' @("GET /api/empresas/$a/filiais 403") {
        param($ip) (Pedir GET "/api/empresas/$a/filiais" -Token $admA.Token -Ip $ip -SemSegredo).Status
    }
    Cenario C12 BLOQUEIO 'Token inventado' '401' @('GET /api/empresas 401') {
        param($ip) (Pedir GET '/api/empresas' -Token ('kw_' + 'A' * 43) -Ip $ip).Status
    }

    Write-Host '== isolamento entre empresas'
    Cenario C13 ISOLAMENTO 'Administrador da A pede a empresa B, uma pessoa da B e a lista de pessoas da B' '404, 404, 404' @("GET /api/empresas/$b 404", "GET /api/pessoas/$pessoaB 404", "GET /api/empresas/$b/pessoas 404") {
        param($ip) ("/api/empresas/$b", "/api/pessoas/$pessoaB", "/api/empresas/$b/pessoas" | ForEach-Object { (Pedir GET $_ -Token $admA.Token -Ip $ip).Status }) -join ', '
    }
    Cenario C14 ISOLAMENTO 'Administrador da A tenta inativar uma pessoa da B e criar outra lá' '404, 404' @("POST /api/pessoas/$pessoaB/inativar 404", "POST /api/empresas/$b/pessoas 404") {
        param($ip) $x = Pedir POST "/api/pessoas/$pessoaB/inativar" -Token $admA.Token -Ip $ip
        $y = Pedir POST "/api/empresas/$b/pessoas" @{ tipo = 'CLIENTE'; natureza = 'F'; documento = (NovoCpf); nome = 'Intruso' } -Token $admA.Token -Ip $ip
        "$($x.Status), $($y.Status)"
    }
    Cenario C15 ISOLAMENTO 'A lista de empresas de cada administrador só traz a dele' 'A vê 1 (a sua); B vê 1 (a sua)' @('GET /api/empresas 200') {
        param($ip) $x = (Pedir GET '/api/empresas' -Token $admA.Token -Ip $ip).Json; $y = (Pedir GET '/api/empresas' -Token $admB.Token -Ip $ip).Json
        "A vê $($x.total) ($(if ($x.itens[0].id -eq $a) { 'a sua' } else { 'outra' })); B vê $($y.total) ($(if ($y.itens[0].id -eq $b) { 'a sua' } else { 'outra' }))"
    }
    Cenario C16 ISOLAMENTO 'O administrador da plataforma cria empresas, mas não vê os dados delas' '404, 404' @("GET /api/empresas/$a 404", "GET /api/pessoas/$pessoaA 404") {
        param($ip) "$((Pedir GET "/api/empresas/$a" -Token $plataforma -Ip $ip).Status), $((Pedir GET "/api/pessoas/$pessoaA" -Token $plataforma -Ip $ip).Status)"
    }
    Cenario C17 ISOLAMENTO 'Uma identidade, dois papéis: na A (operador) cadastra; na B (consulta) só lê' 'A: 201; B: lê 200, cadastra 403' @('EMPRESA_ESCOLHIDA', "POST /api/empresas/$a/pessoas 201", "POST /api/empresas/$b/pessoas 403") {
        param($ip)
        $novo = { @{ tipo = 'CLIENTE'; natureza = 'F'; documento = (NovoCpf); nome = 'Cadastro do operador' } }
        $na = (Exigir (Pedir POST '/api/auth/empresa' @{ empresaId = $a } -Token $operador.Token -Ip $ip) 200 'escolher A').Json.token
        $x = Pedir POST "/api/empresas/$a/pessoas" (& $novo) -Token $na -Ip $ip
        $nb = (Exigir (Pedir POST '/api/auth/empresa' @{ empresaId = $b } -Token $na -Ip $ip) 200 'escolher B').Json.token
        $y = Pedir GET "/api/pessoas/$pessoaB" -Token $nb -Ip $ip
        $z = Pedir POST "/api/empresas/$b/pessoas" (& $novo) -Token $nb -Ip $ip
        $operador.Token = $nb
        "A: $($x.Status); B: lê $($y.Status), cadastra $($z.Status)"
    }
    Cenario C18 ISOLAMENTO 'Com a sessão na B, a mesma pessoa não alcança a A' '404' @("GET /api/pessoas/$pessoaA 404") {
        param($ip) (Pedir GET "/api/pessoas/$pessoaA" -Token $operador.Token -Ip $ip).Status
    }

    Write-Host '== papeis e permissoes'
    Cenario C19 PAPEIS 'Consulta lê a pessoa com o documento mascarado' '200, mascarado' @("GET /api/pessoas/$pessoaA 200") {
        param($ip) $r = Pedir GET "/api/pessoas/$pessoaA" -Token $consulta.Token -Ip $ip
        "$($r.Status), $(if ($r.Texto -notmatch $cpfA -and $r.Json.documento -match '\*') { 'mascarado' } else { 'EXPOSTO' })"
    }
    Cenario C20 PAPEIS 'Consulta tenta revelar o documento, cadastrar e listar usuários' '403, 403, 403' @("GET /api/pessoas/$pessoaA/documento 403", "POST /api/empresas/$a/pessoas 403", 'GET /api/usuarios 403') {
        param($ip) $x = Pedir GET "/api/pessoas/$pessoaA/documento" -Token $consulta.Token -Ip $ip
        $y = Pedir POST "/api/empresas/$a/pessoas" @{ tipo = 'CLIENTE'; natureza = 'F'; documento = (NovoCpf); nome = 'Sem permissao' } -Token $consulta.Token -Ip $ip
        "$($x.Status), $($y.Status), $((Pedir GET '/api/usuarios' -Token $consulta.Token -Ip $ip).Status)"
    }
    Cenario C21 PAPEIS 'Administrador revela o documento, e a consulta fica registrada' '200, documento completo' @("GET /api/pessoas/$pessoaA/documento 200") {
        param($ip) $r = Pedir GET "/api/pessoas/$pessoaA/documento" -Token $admA.Token -Ip $ip
        "$($r.Status), $(if ($r.Json.documento -eq $cpfA) { 'documento completo' } else { 'documento errado' })"
    }
    Cenario C22 PAPEIS 'Consulta tenta se promover a administrador' '403' @("PUT /api/usuarios/$($consulta.Id)/perfil 403") -Proibido "^PERFIL_TROCADO .* por USUARIO:$($consulta.Id)`$" {
        param($ip) (Pedir PUT "/api/usuarios/$($consulta.Id)/perfil" @{ perfilId = $perfis['A/ADMINISTRADOR'] } -Token $consulta.Token -Ip $ip).Status
    }
    Cenario C23 PAPEIS 'A empresa não fica sem administrador: o único tenta se rebaixar' '422' @("PUT /api/usuarios/$($admA.Id)/perfil 422") -Proibido "^PERFIL_TROCADO .* de USUARIO:$($admA.Id) " {
        param($ip) (Pedir PUT "/api/usuarios/$($admA.Id)/perfil" @{ perfilId = $perfis['A/CONSULTA'] } -Token $admA.Token -Ip $ip).Status
    }
    Cenario C24 PAPEIS 'Troca de cargo vale na hora, na mesma sessão (consulta vira operador e cadastra)' '204, depois 201' @("PUT /api/usuarios/$($consulta.Id)/perfil 204", "POST /api/empresas/$a/pessoas 201") -NoBanco "PERFIL_TROCADO CONSULTA > OPERADOR de USUARIO:$($consulta.Id) por USUARIO:$($admA.Id)" {
        param($ip) $x = Pedir PUT "/api/usuarios/$($consulta.Id)/perfil" @{ perfilId = $perfis['A/OPERADOR'] } -Token $admA.Token -Ip $ip
        $y = Pedir POST "/api/empresas/$a/pessoas" @{ tipo = 'CLIENTE'; natureza = 'F'; documento = (NovoCpf); nome = 'Depois da promocao' } -Token $consulta.Token -Ip $ip
        "$($x.Status), depois $($y.Status)"
    }
    Cenario C25 PAPEIS 'Promovido a administrador sem 2FA: a sessão de senha para de servir até ativá-lo' '204, depois 403' @("PUT /api/usuarios/$($consulta.Id)/perfil 204", 'GET /api/empresas 403') -NoBanco "PERFIL_TROCADO OPERADOR > ADMINISTRADOR de USUARIO:$($consulta.Id) por USUARIO:$($admA.Id)" {
        param($ip) $x = Pedir PUT "/api/usuarios/$($consulta.Id)/perfil" @{ perfilId = $perfis['A/ADMINISTRADOR'] } -Token $admA.Token -Ip $ip
        "$($x.Status), depois $((Pedir GET '/api/empresas' -Token $consulta.Token -Ip $ip).Status)"
    }

    Write-Host '== o que cada cargo ve'
    Cenario C29 PAPEIS 'Cargo criado pela empresa (Atendente), só com o nome dos clientes: o documento não vem' '200, só o nome; documento oculto' @("GET /api/pessoas/$pessoaA 200") {
        param($ip) $r = Pedir GET "/api/pessoas/$pessoaA" -Token $atendente.Token -Ip $ip
        "$($r.Status), $(if ($r.Json.nome -eq 'Cliente da A') { 'só o nome' } else { 'sem o nome' }); documento $(Get-Documento $r $cpfA)"
    }
    Cenario C30 PAPEIS 'Atendente tenta chegar ao dado escondido por outro caminho: revelar o documento, abrir contatos e endereços, ordenar a lista pelo documento' '403, 403, 403, 400' @("GET /api/pessoas/$pessoaA/documento 403", "GET /api/pessoas/$pessoaA/contatos 403", "GET /api/pessoas/$pessoaA/enderecos 403", "GET /api/empresas/$a/pessoas 400") {
        param($ip) ("/api/pessoas/$pessoaA/documento", "/api/pessoas/$pessoaA/contatos", "/api/pessoas/$pessoaA/enderecos", "/api/empresas/$a/pessoas?sort=documento" | ForEach-Object { (Pedir GET $_ -Token $atendente.Token -Ip $ip).Status }) -join ', '
    }
    Cenario C31 PAPEIS 'Pessoa de um tipo que o cargo não alcança (fornecedor): não abre nem aparece na lista' '404; lista só com clientes' @("GET /api/pessoas/$fornecedorA 404", "GET /api/empresas/$a/pessoas 200") {
        param($ip) $x = Pedir GET "/api/pessoas/$fornecedorA" -Token $atendente.Token -Ip $ip
        $tipos = @((Pedir GET "/api/empresas/$a/pessoas" -Token $atendente.Token -Ip $ip).Json.itens | ForEach-Object { $_.tipo } | Sort-Object -Unique)
        "$($x.Status); lista $(if ("$tipos" -eq 'CLIENTE') { 'só com clientes' } else { "com: $tipos" })"
    }
    Cenario C32 PAPEIS 'Administrador libera o documento ao cargo Atendente: aparece na hora, na mesma sessão, e mascarado' 'antes oculto; 204; depois mascarado' @("PUT /api/perfis/$cargoAtendente/permissoes 204", "GET /api/pessoas/$pessoaA 200") -NoBanco "PERMISSAO_ADICIONADA ATENDENTE: PESSOA_DOCUMENTO_LER por USUARIO:$($admA.Id)" {
        param($ip) $antes = Get-Documento (Pedir GET "/api/pessoas/$pessoaA" -Token $atendente.Token -Ip $ip) $cpfA
        $x = Pedir PUT "/api/perfis/$cargoAtendente/permissoes" @{ permissoes = $soClientes + 'PESSOA_DOCUMENTO_LER' } -Token $admA.Token -Ip $ip
        "antes $antes; $($x.Status); depois $(Get-Documento (Pedir GET "/api/pessoas/$pessoaA" -Token $atendente.Token -Ip $ip) $cpfA)"
    }
    Cenario C33 ISOLAMENTO 'O cargo Atendente existe nas duas empresas: a liberação dada na A não vale na B, e o administrador da B não mexe no cargo da A' 'A: mascarado; B: oculto; mexer no da A: 404' @("GET /api/pessoas/$pessoaA 200", "GET /api/pessoas/$pessoaB 200", "PUT /api/perfis/$cargoAtendente/permissoes 404") -Proibido "^PERMISSAO_.* por USUARIO:$($admB.Id)`$(?<!PERMISSAO_ADICIONADA ATENDENTE: (PESSOA_LER|TIPO_CLIENTE) por USUARIO:$($admB.Id))" {
        param($ip) $x = Pedir GET "/api/pessoas/$pessoaA" -Token $atendente.Token -Ip $ip
        $y = Pedir GET "/api/pessoas/$pessoaB" -Token $atendenteB.Token -Ip $ip
        $z = Pedir PUT "/api/perfis/$cargoAtendente/permissoes" @{ permissoes = @() } -Token $admB.Token -Ip $ip
        "A: $(Get-Documento $x $cpfA); B: $(Get-Documento $y $cpfB); mexer no da A: $($z.Status)"
    }

    Write-Host '== quem cuida dos usuarios e dos cargos'
    $peloSocio = "por USUARIO:$($socio.Id)"
    Cenario C34 PAPEIS 'Administrador libera ao cargo Sócio cuidar dos cargos: a sessão aberta do sócio para de servir até ele ativar o 2FA' '204; 403 sem o 2FA; 200 com ele' @("PUT /api/perfis/$cargoSocio/permissoes 204", 'GET /api/empresas 403', 'POST /api/auth/2fa/ativar 204', 'GET /api/perfis 200') -NoBanco "PERMISSAO_ADICIONADA SOCIO: PERFIL_GERENCIAR por USUARIO:$($admA.Id)", "TOTP_ATIVADO de USUARIO:$($socio.Id)" {
        param($ip) $x = Pedir PUT "/api/perfis/$cargoSocio/permissoes" @{ permissoes = $doSocio + 'PERFIL_GERENCIAR' } -Token $admA.Token -Ip $ip
        $y = Pedir GET '/api/empresas' -Token $socio.Token -Ip $ip
        $socio.Totp = (Pedir POST '/api/auth/2fa/iniciar' -Token $socio.Token -Ip $ip).Json.segredo -replace '\s', ''
        $r = Pedir POST '/api/auth/2fa/ativar' @{ codigo = (Get-Codigo $socio.Totp) } -Token $socio.Token -Ip $ip
        if ($r.Json.token) { $socio.Token = $r.Json.token }
        "$($x.Status); $($y.Status) sem o 2FA; $((Pedir GET '/api/perfis' -Token $socio.Token -Ip $ip).Status) com ele"
    }
    Cenario C35 PAPEIS 'Sócio cria um cargo que não pode mais do que o dele (Recepção) e o dá ao atendente' '201, 204' @('POST /api/perfis 201', "PUT /api/usuarios/$($atendente.Id)/perfil 204") -NoBanco "PERFIL_CRIADO RECEPCAO $peloSocio", "PERFIL_TROCADO ATENDENTE > RECEPCAO de USUARIO:$($atendente.Id) $peloSocio" {
        param($ip) $x = Pedir POST '/api/perfis' @{ nome = 'RECEPCAO'; permissoes = $soClientes } -Token $socio.Token -Ip $ip
        $script:cargoRecepcao = $x.Json.id
        "$($x.Status), $((Pedir PUT "/api/usuarios/$($atendente.Id)/perfil" @{ perfilId = $cargoRecepcao } -Token $socio.Token -Ip $ip).Status)"
    }
    Cenario C36 PAPEIS 'Sócio tenta virar administrador, promover o atendente a administrador e rebaixar o administrador' '403, 403, 403' @("PUT /api/usuarios/$($socio.Id)/perfil 403", "PUT /api/usuarios/$($atendente.Id)/perfil 403", "PUT /api/usuarios/$($admA.Id)/perfil 403") -Proibido "^PERFIL_TROCADO .*(ADMINISTRADOR|SOCIO).* $peloSocio`$" {
        param($ip) $x = Pedir PUT "/api/usuarios/$($socio.Id)/perfil" @{ perfilId = $perfis['A/ADMINISTRADOR'] } -Token $socio.Token -Ip $ip
        $y = Pedir PUT "/api/usuarios/$($atendente.Id)/perfil" @{ perfilId = $perfis['A/ADMINISTRADOR'] } -Token $socio.Token -Ip $ip
        "$($x.Status), $($y.Status), $((Pedir PUT "/api/usuarios/$($admA.Id)/perfil" @{ perfilId = $cargoRecepcao } -Token $socio.Token -Ip $ip).Status)"
    }
    Cenario C37 PAPEIS 'Só o administrador dá ou tira a liberação: o sócio tenta dá-la a um cargo novo, dá-la à Recepção e mudar a do próprio cargo' '403, 403, 403' @('POST /api/perfis 403', "PUT /api/perfis/$cargoRecepcao/permissoes 403", "PUT /api/perfis/$cargoSocio/permissoes 403") -Proibido "^(PERMISSAO_.*(PERFIL|USUARIO)_GERENCIAR|PERFIL_CRIADO CHEFE|PERMISSAO_.* SOCIO:).* $peloSocio`$" {
        param($ip) $x = Pedir POST '/api/perfis' @{ nome = 'CHEFE'; permissoes = @('PERFIL_GERENCIAR') } -Token $socio.Token -Ip $ip
        $y = Pedir PUT "/api/perfis/$cargoRecepcao/permissoes" @{ permissoes = $soClientes + 'USUARIO_GERENCIAR' } -Token $socio.Token -Ip $ip
        "$($x.Status), $($y.Status), $((Pedir PUT "/api/perfis/$cargoSocio/permissoes" @{ permissoes = $doSocio + 'PERFIL_GERENCIAR' + 'USUARIO_GERENCIAR' } -Token $socio.Token -Ip $ip).Status)"
    }
    Cenario C38 PAPEIS 'Sócio tenta dar o que ele mesmo não tem: ver o documento inteiro' '403' @("PUT /api/perfis/$cargoRecepcao/permissoes 403") -Proibido "^PERMISSAO_.*DOCUMENTO_REVELAR $peloSocio`$" {
        param($ip) (Pedir PUT "/api/perfis/$cargoRecepcao/permissoes" @{ permissoes = $soClientes + 'PESSOA_DOCUMENTO_LER' + 'DOCUMENTO_REVELAR' } -Token $socio.Token -Ip $ip).Status
    }
    Cenario C39 PAPEIS 'As liberações são separadas: quem só cuida dos cargos não tira o acesso de ninguém nem convida' '403, 403' @("POST /api/usuarios/$($atendente.Id)/desativar 403", 'POST /api/usuarios/convites-de-vinculo 403') -Proibido "^VINCULO_.* $peloSocio`$(?<!^VINCULO_DESATIVADO RECEPCAO de USUARIO:$($atendente.Id) $peloSocio)" {
        param($ip) $x = Pedir POST "/api/usuarios/$($atendente.Id)/desativar" -Token $socio.Token -Ip $ip
        "$($x.Status), $((Pedir POST '/api/usuarios/convites-de-vinculo' @{ email = $atendenteB.Email; perfilId = $cargoRecepcao } -Token $socio.Token -Ip $ip).Status)"
    }
    Cenario C40 PAPEIS 'Administrador troca a liberação do sócio para a dos usuários: na mesma sessão, ele tira o acesso do atendente e já não cria cargo' '204; 204, 403' @("PUT /api/perfis/$cargoSocio/permissoes 204", "POST /api/usuarios/$($atendente.Id)/desativar 204", 'POST /api/perfis 403') -NoBanco "PERMISSAO_ADICIONADA SOCIO: USUARIO_GERENCIAR por USUARIO:$($admA.Id)", "PERMISSAO_REMOVIDA SOCIO: PERFIL_GERENCIAR por USUARIO:$($admA.Id)", "VINCULO_DESATIVADO RECEPCAO de USUARIO:$($atendente.Id) $peloSocio" -Proibido "^PERFIL_CRIADO CAIXA " {
        param($ip) $x = Pedir PUT "/api/perfis/$cargoSocio/permissoes" @{ permissoes = $doSocio + 'USUARIO_GERENCIAR' } -Token $admA.Token -Ip $ip
        $y = Pedir POST "/api/usuarios/$($atendente.Id)/desativar" -Token $socio.Token -Ip $ip
        "$($x.Status); $($y.Status), $((Pedir POST '/api/perfis' @{ nome = 'CAIXA'; permissoes = $soClientes } -Token $socio.Token -Ip $ip).Status)"
    }
    Cenario C41 PAPEIS 'Administrador tira a liberação: vale na hora, com o sócio logado' '204, depois 403' @("PUT /api/perfis/$cargoSocio/permissoes 204", 'GET /api/usuarios 403') -NoBanco "PERMISSAO_REMOVIDA SOCIO: USUARIO_GERENCIAR por USUARIO:$($admA.Id)" {
        param($ip) $x = Pedir PUT "/api/perfis/$cargoSocio/permissoes" @{ permissoes = $doSocio } -Token $admA.Token -Ip $ip
        "$($x.Status), depois $((Pedir GET '/api/usuarios' -Token $socio.Token -Ip $ip).Status)"
    }

    Write-Host '== sessoes que deixam de valer'
    Cenario C26 BLOQUEIO 'Acesso retirado: a sessão aberta da pessoa cai na hora' '204, depois 401' @("POST /api/usuarios/$($consulta.Id)/desativar 204", 'GET /api/empresas 401') -NoBanco "VINCULO_DESATIVADO ADMINISTRADOR de USUARIO:$($consulta.Id) por USUARIO:$($admA.Id)" {
        param($ip) $x = Pedir POST "/api/usuarios/$($consulta.Id)/desativar" -Token $admA.Token -Ip $ip
        "$($x.Status), depois $((Pedir GET '/api/empresas' -Token $consulta.Token -Ip $ip).Status)"
    }
    Cenario C27 BLOQUEIO 'Depois de sair, o token antigo não serve' '204, depois 401' @('LOGOUT', 'GET /api/empresas 401') {
        param($ip) $x = Pedir POST '/api/auth/logout' -Token $admB.Token -Ip $ip
        "$($x.Status), depois $((Pedir GET '/api/empresas' -Token $admB.Token -Ip $ip).Status)"
    }

    # ---- a evidencia: o que a trilha gravou para o IP de cada cenario ----
    Write-Host '== evidencia na trilha de auditoria'
    $log = "${schema}_LOG"
    $desde = "TO_TIMESTAMP('$inicio', 'YYYY-MM-DD HH24:MI:SS')"
    $h = "TO_CHAR(DATA_HORA, 'YYYY-MM-DD HH24:MI:SS')"
    $emp = "$a, $b"
    $linhas = Invoke-Sql @"
SELECT IP_ORIGEM || '|' || $h || '|LOG_SEGURANCA|' || USUARIO_ID || '|' || EVENTO FROM $log.LOG_SEGURANCA WHERE DATA_HORA >= $desde AND IP_ORIGEM IS NOT NULL ORDER BY ORDEM;
SELECT IP_ORIGEM || '|' || $h || '|TENTATIVA_LOGIN|' || USUARIO_ID || '|' || METODO || ' ' || CASE WHEN SUCESSO THEN 'aceita' ELSE 'recusada: ' || MOTIVO END FROM $log.TENTATIVA_LOGIN WHERE DATA_HORA >= $desde ORDER BY ID;
SELECT IP_ORIGEM || '|' || $h || '|LOG_ACESSO|' || REPLACE(USUARIO, 'USUARIO:') || '|' || METODO || ' ' || CAMINHO || ' ' || STATUS FROM $log.LOG_ACESSO WHERE DATA_HORA >= $desde ORDER BY ID;
SELECT 'gatilho|' || $h || '|LOG_SEGURANCA|' || USUARIO_ID || '|' || EVENTO || ' de USUARIO:' || USUARIO_ID FROM $log.LOG_SEGURANCA WHERE DATA_HORA >= $desde AND EVENTO = 'TOTP_ATIVADO' ORDER BY ORDEM;
SELECT 'gatilho|' || $h || '|LOG_PERMISSAO|' || USUARIO_ID || '|' || EVENTO || ' ' || PERFIL_ANTERIOR || CASE WHEN PERFIL_ANTERIOR IS NOT NULL AND PERFIL_NOVO IS NOT NULL THEN ' > ' END || PERFIL_NOVO
    || CASE WHEN PERMISSAO IS NOT NULL THEN ': ' || PERMISSAO END || CASE WHEN USUARIO_ID IS NOT NULL THEN ' de USUARIO:' || USUARIO_ID END || ' por ' || FEITO_POR
  FROM $log.LOG_PERMISSAO WHERE DATA_HORA >= $desde AND EMPRESA_ID IN ($emp) ORDER BY ORDEM;
SELECT 'quebras|' || (SELECT COUNT(*) FROM $log.V_LOG_ALTERACAO_QUEBRAS) || '|' || (SELECT COUNT(*) FROM $log.V_LOG_SEGURANCA_QUEBRAS) || '|' || (SELECT COUNT(*) FROM $log.V_LOG_PERMISSAO_QUEBRAS) || '|' FROM dual;
"@
    $trilha = foreach ($l in $linhas) {
        $p = $l.Split('|', 5)
        if ($p.Count -eq 5 -and $p[0] -ne 'quebras') { [pscustomobject]@{ Ip = $p[0]; HoraUtc = $p[1]; Tabela = $p[2]; Usuario = $p[3]; Registro = $p[4] } }
    }
    $doGatilho = @($trilha | Where-Object { $_.Ip -eq 'gatilho' })
    $evidencias = New-Object System.Collections.Generic.List[object]
    foreach ($c in $cenarios) {
        $minhas = @($trilha | Where-Object { $_.Ip -eq $c.Ip })
        if ($c.Id -eq 'C11') {
            # Sem o segredo, a API nao acredita no IP informado: a linha tem de estar com OUTRO IP, o da conexao.
            if ($minhas.Count) { $c.RespostaCerta = $false; $c.Obtido += ' (a trilha aceitou o IP forjado)' }
            $minhas = @($trilha | Where-Object { $_.Tabela -ceq 'LOG_ACESSO' -and $_.Registro -ceq "GET /api/empresas/$a/filiais 403" })
        }
        $faltou = @($c.Trilha | Where-Object { $t = $_; -not ($minhas | Where-Object { Test-Prova $t $_ }) })
        foreach ($linha in $c.NoBanco) {
            $achadas = @($doGatilho | Where-Object { $_.Registro -ceq $linha })
            if ($achadas.Count -eq 1) { $minhas += $achadas } else { $faltou += "$linha ($($achadas.Count) vezes)" }
        }
        $indevidas = @(if ($c.Proibido) { $doGatilho | Where-Object { $_.Registro -cmatch $c.Proibido } })
        $c.Evidencia = (@($c.Trilha) + @($c.NoBanco) | Where-Object { $_ }) -join '; '
        if ($faltou.Count) { $c.Evidencia = 'FALTOU: ' + ($faltou -join '; ') }
        if ($indevidas.Count) { $c.Evidencia = 'NAO PODIA ESTAR: ' + (($indevidas | ForEach-Object { $_.Registro }) -join '; ') }
        $c.Aprovado = $c.RespostaCerta -and -not $faltou.Count -and -not $indevidas.Count
        foreach ($m in $minhas) { $evidencias.Add([pscustomobject]@{ Cenario = $c.Id; IpDeOrigem = $m.Ip; HoraUtc = $m.HoraUtc; Tabela = $m.Tabela; UsuarioId = $m.Usuario; Registro = $m.Registro }) }
    }
    $q = ($linhas | Where-Object { $_ -like 'quebras|*' }).Split('|')
    $integra = "$($q[1]), $($q[2]), $($q[3]) quebras"
    $cenarios.Add([pscustomobject]@{ Id = 'C28'; Criterio = 'TRILHA'; Descricao = 'A corrente de hash dos três logs (alterações, segurança e permissões) está íntegra depois de tudo'
            Esperado = '0, 0, 0 quebras'; Obtido = $integra; Ip = '-'; Trilha = @(); Evidencia = 'V_LOG_ALTERACAO_QUEBRAS; V_LOG_SEGURANCA_QUEBRAS; V_LOG_PERMISSAO_QUEBRAS'
            RespostaCerta = $true; Aprovado = ($integra -eq '0, 0, 0 quebras') })
} catch {
    # Parou no meio: tambem fica no historico, senao uma rodada ruim sumiria sem ninguem saber.
    if ($cenarios.Count) { Add-Historico "**interrompida** depois do $($cenarios[$cenarios.Count - 1].Id)" -SemRelatorio }
    throw
} finally {
    Remove-Item Env:\VAULT_TOKEN, Env:\KW_C -ErrorAction SilentlyContinue
    if ($plataforma) {
        foreach ($e in $criadas) { [void](Pedir POST "/api/plataforma/empresas/$e/inativar" -Token $plataforma -Ip $ipBase) }
        [void](Pedir POST '/api/auth/logout' -Token $plataforma -Ip $ipBase)
    }
    if ($conteiner) { [void](Invoke-Docker @('stop', '-t', '5', $conteiner)) }
}

# ---- relatorio ---------------------------------------------------------------------------------------

$aprovados = @($cenarios | Where-Object { $_.Aprovado }).Count
$nomes = [ordered]@{ CONCESSAO = 'Concessão de acesso autorizado'; BLOQUEIO = 'Bloqueio de acesso indevido'; ISOLAMENTO = 'Isolamento entre empresas'
    PAPEIS = 'Papéis e permissões'; TRILHA = 'Integridade da trilha' }
$md = New-Object System.Collections.Generic.List[string]
$md.Add('# Resultado da avaliação por cenários'); $md.Add('')
$md.Add("Gerado por ``scripts/avaliar-cenarios.ps1`` em $($quando.ToString('dd/MM/yyyy HH:mm')), no ambiente $ambiente, rodada ``$marca`` ($tipo; $versao). **$aprovados de $($cenarios.Count) cenários aprovados.**")
$md.Add(''); $md.Add('Um cenário só é aprovado quando a resposta foi a esperada **e** o registro esperado está na trilha de auditoria. O método, os critérios e os limites estão em [`avaliacao.md`](../avaliacao.md); as linhas da trilha, em [`trilha.csv`](trilha.csv); as outras rodadas, no [histórico](rodadas/README.md).')
$md.Add(''); $md.Add('| Critério | Cenários | Aprovados |'); $md.Add('|---|---|---|')
foreach ($k in $nomes.Keys) { $g = @($cenarios | Where-Object { $_.Criterio -eq $k }); $md.Add("| $($nomes[$k]) | $($g.Count) | $(@($g | Where-Object { $_.Aprovado }).Count) |") }
foreach ($k in $nomes.Keys) {
    $md.Add(''); $md.Add("## $($nomes[$k])"); $md.Add('')
    $md.Add('| Cenário | Situação simulada | Esperado | Obtido | Registro na trilha | Resultado |'); $md.Add('|---|---|---|---|---|---|')
    foreach ($c in ($cenarios | Where-Object { $_.Criterio -eq $k })) {
        $md.Add("| $($c.Id) | $($c.Descricao) | $($c.Esperado) | $($c.Obtido) | ``$($c.Evidencia)``$(if ($c.Proibido) { '; a tentativa não deixou mudança no `LOG_PERMISSAO`' }) | $(if ($c.Aprovado) { 'Aprovado' } else { '**Reprovado**' }) |")
    }
}
$texto = ($md -join "`n") + "`n"
$csv = (($evidencias | ConvertTo-Csv -NoTypeInformation) -join "`n") + "`n"
# Primeiro a pasta da rodada, que e so dela; depois a copia da ultima, no endereco de sempre.
$pasta = Join-Path $rodadas $rodada
[void](New-Item -ItemType Directory -Path $pasta)
[IO.File]::WriteAllText((Join-Path $pasta 'resultado.md'), $texto.Replace('](../avaliacao.md)', '](../../../avaliacao.md)').Replace('](rodadas/README.md)', '](../README.md)'), $utf8)
[IO.File]::WriteAllText((Join-Path $pasta 'trilha.csv'), $csv, $utf8)
Add-Historico "$(if ($aprovados -eq $cenarios.Count) { "$aprovados de $($cenarios.Count)" } else { "**$aprovados de $($cenarios.Count)**; reprovados: $((@($cenarios | Where-Object { -not $_.Aprovado }).Id) -join ', ')" })"
[IO.File]::WriteAllText((Join-Path $Saida 'resultado.md'), $texto, $utf8)
[IO.File]::WriteAllText((Join-Path $Saida 'trilha.csv'), $csv, $utf8)

Write-Host ''
Write-Host "RESULTADO: $aprovados de $($cenarios.Count) cenarios aprovados; $($evidencias.Count) linhas de trilha. Relatorio em $pasta"
$reprovados = @($cenarios | Where-Object { -not $_.Aprovado })
foreach ($c in $reprovados) { Write-Host "  REPROVADO $($c.Id): esperado '$($c.Esperado)', obtido '$($c.Obtido)'; trilha: $($c.Evidencia)" }
if ($reprovados.Count) { exit 1 }
