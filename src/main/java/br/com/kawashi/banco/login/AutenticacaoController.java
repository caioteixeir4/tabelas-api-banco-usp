package br.com.kawashi.banco.login;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * O login por passkey. Quem chama e o BFF (servidor do site); as respostas de passkey sao o
 * {@code PublicKeyCredential.toJSON()} do navegador, repassado como veio. Ver as regras em
 * {@link ServicoDeLogin}, {@link Passkeys} e {@link Tokens}.
 */
@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {

    public record PedidoDeLogin(@NotNull(message = "Informe a credencial") JsonNode credencial) {
    }

    public record PedidoDeConvite(
            @NotBlank(message = "Informe o convite") @Size(max = 100) String convite) {
    }

    public record AceiteDeConvite(
            @NotBlank(message = "Informe o convite") @Size(max = 100) String convite,
            @NotBlank(message = "Dê um nome à passkey (ex.: Notebook)") @Size(max = 60, message = "O nome aceita no máximo 60 caracteres")
            @Pattern(regexp = "[\\p{L}0-9 .,\\-()']+", message = "Use só letras, números e pontuação simples") String nome,
            @NotNull(message = "Informe a credencial") JsonNode credencial) {
    }

    public record NovaPasskey(
            @NotBlank(message = "Dê um nome à passkey (ex.: Celular)") @Size(max = 60, message = "O nome aceita no máximo 60 caracteres")
            @Pattern(regexp = "[\\p{L}0-9 .,\\-()']+", message = "Use só letras, números e pontuação simples") String nome,
            @NotNull(message = "Informe a credencial") JsonNode credencial) {
    }

    public record PedidoDeRecuperacao(
            @NotBlank(message = "Informe o e-mail") @Size(max = 150) String email,
            @NotBlank(message = "Informe o código") @Size(max = 40) String codigo) {

        @Override
        public String toString() {
            return "PedidoDeRecuperacao[***]";
        }
    }

    /**
     * As horas saem com fuso explicito (UTC, "Z"): o banco grava tudo em UTC. {@code dispositivo}: o
     * segredo de "confiar neste computador" (o BFF guarda num cookie HttpOnly e nao repassa ao site).
     */
    public record RespostaDoLogin(String token, String tipo, String escopo, OffsetDateTime expiraEm, OffsetDateTime expiraAbsolutoEm,
            List<String> codigosDeRecuperacao, String dispositivo) {
    }

    public record Eu(long usuarioId, long pessoaId, String escopo, OffsetDateTime expiraEm, OffsetDateTime expiraAbsolutoEm,
            Long empresaId, java.util.Set<String> permissoes, boolean adminPlataforma, boolean termosPendentes,
            boolean exige2fa, ServicoDeSenha.Conta conta) {
    }

    // ---- pedidos do login por senha ----

    public record LoginComSenha(
            @NotBlank(message = "Informe o e-mail, o nome de usuário ou o celular") @Size(max = 150) String identificador,
            @NotBlank(message = "Informe a senha") @Size(max = 200) String senha) {

        @Override
        public String toString() {
            return "LoginComSenha[***]";
        }
    }

    public record CodigoDoSegundoFator(
            @NotBlank(message = "Refaça o login") @Size(max = 100) String desafio,
            @NotBlank(message = "Informe o código do app autenticador") @Size(max = 10) String codigo,
            boolean confiar,
            @Size(max = 100) String nomeDoComputador) {

        @Override
        public String toString() {
            return "CodigoDoSegundoFator[***]";
        }
    }

    public record PedidoDeEsqueci(@NotBlank(message = "Informe o e-mail, o nome de usuário ou o celular") @Size(max = 150) String identificador) {

        @Override
        public String toString() {
            return "PedidoDeEsqueci[***]";
        }
    }

    public record PedidoDeRedefinicao(
            @NotBlank(message = "Informe o link") @Size(max = 100) String convite,
            @NotBlank(message = "Informe a senha nova") @Size(max = 200) String senha,
            @Size(max = 10) String codigo) {

        @Override
        public String toString() {
            return "PedidoDeRedefinicao[***]";
        }
    }

    public record ConviteComSenha(
            @NotBlank(message = "Informe o convite") @Size(max = 100) String convite,
            @NotBlank(message = "Informe a senha") @Size(max = 200) String senha) {

        @Override
        public String toString() {
            return "ConviteComSenha[***]";
        }
    }

    public record NovaSenha(@Size(max = 200) String atual, @NotBlank(message = "Informe a senha nova") @Size(max = 200) String nova) {

        @Override
        public String toString() {
            return "NovaSenha[***]";
        }
    }

    public record ConfirmacaoComSenha(@NotBlank(message = "Informe a senha") @Size(max = 200) String senha, @Size(max = 10) String codigo) {

        @Override
        public String toString() {
            return "ConfirmacaoComSenha[***]";
        }
    }

    public record CodigoDoApp(@NotBlank(message = "Informe o código do app autenticador") @Size(max = 10) String codigo) {

        @Override
        public String toString() {
            return "CodigoDoApp[***]";
        }
    }

    /** Nulo = nao mexer; texto vazio = remover. */
    public record NovosIdentificadores(@Size(max = 30, message = "O nome de usuário aceita no máximo 30 caracteres") String nomeUsuario,
            @Size(max = 25) String celular, Boolean loginPorCelular) {
    }

    public record EscolhaDeEmpresa(@NotNull(message = "Informe a empresa") Long empresaId) {
    }

    public record AceiteDeTermos(@NotNull(message = "Informe os termos aceitos") @Size(min = 1, max = 10, message = "Informe os termos aceitos")
            List<@NotNull Long> termos) {
    }

    private final ServicoDeLogin servico;
    private final br.com.kawashi.banco.autorizacao.Autorizacao autorizacao;
    private final Termos termos;
    private final br.com.kawashi.banco.autorizacao.ConvitesDeVinculo convitesDeVinculo;
    private final ServicoDeSenha senhas;

    public AutenticacaoController(ServicoDeLogin servico, br.com.kawashi.banco.autorizacao.Autorizacao autorizacao, Termos termos,
            br.com.kawashi.banco.autorizacao.ConvitesDeVinculo convitesDeVinculo, ServicoDeSenha senhas) {
        this.senhas = senhas;
        this.convitesDeVinculo = convitesDeVinculo;
        this.servico = servico;
        this.autorizacao = autorizacao;
        this.termos = termos;
    }

    // ---- sem token ---------------------------------------------------------------------------

    @PostMapping("/passkey/login/opcoes")
    public ResponseEntity<?> opcoesDeLogin(HttpServletRequest requisicao) {
        return responder(servico.opcoesDeLogin(FiltroDoBff.ipDoCliente(requisicao)), "Não foi possível entrar.");
    }

    @PostMapping("/passkey/login")
    public ResponseEntity<?> entrar(@Valid @RequestBody PedidoDeLogin pedido, HttpServletRequest requisicao) {
        return responder(servico.entrar(pedido.credencial().toString(), FiltroDoBff.ipDoCliente(requisicao)), "Não foi possível entrar.");
    }

    @PostMapping("/convite/opcoes")
    public ResponseEntity<?> opcoesDoConvite(@Valid @RequestBody PedidoDeConvite pedido, HttpServletRequest requisicao) {
        return responder(servico.opcoesDoConvite(pedido.convite(), FiltroDoBff.ipDoCliente(requisicao)), "Convite inválido, já usado ou vencido.");
    }

    @PostMapping("/convite")
    public ResponseEntity<?> aceitarConvite(@Valid @RequestBody AceiteDeConvite pedido, HttpServletRequest requisicao) {
        return responder(servico.aceitarConvite(pedido.convite(), pedido.credencial().toString(), pedido.nome().strip(),
                FiltroDoBff.ipDoCliente(requisicao)), "Não foi possível cadastrar a passkey com este convite.");
    }

    @PostMapping("/recuperacao")
    public ResponseEntity<?> recuperar(@Valid @RequestBody PedidoDeRecuperacao pedido, HttpServletRequest requisicao) {
        return responder(servico.recuperar(pedido.email(), pedido.codigo(), FiltroDoBff.ipDoCliente(requisicao)),
                "E-mail ou código de recuperação inválido.");
    }

    // ---- login por senha (sem token) ------------------------------------------------------------

    private static final String RECUSA_DA_SENHA = "Identificador ou senha inválidos. Depois de várias tentativas erradas, a senha fica "
            + "bloqueada por alguns minutos.";

    /** 200 com o token, ou 200 com {@code segundoFator: true} e o desafio do passo do codigo. */
    @PostMapping("/senha/login")
    public ResponseEntity<?> entrarComSenha(@Valid @RequestBody LoginComSenha pedido, HttpServletRequest requisicao) {
        return responder(senhas.entrar(pedido.identificador(), pedido.senha(), requisicao.getHeader(DispositivosConfiaveis.CABECALHO),
                FiltroDoBff.ipDoCliente(requisicao)), RECUSA_DA_SENHA);
    }

    /** Codigo errado (e ainda pode tentar): 422 com um desafio novo. */
    @PostMapping("/senha/segundo-fator")
    public ResponseEntity<?> segundoFator(@Valid @RequestBody CodigoDoSegundoFator pedido, HttpServletRequest requisicao) {
        return responder(senhas.segundoFator(pedido.desafio(), pedido.codigo(), pedido.confiar(), pedido.nomeDoComputador(),
                FiltroDoBff.ipDoCliente(requisicao)), "Código inválido ou vencido. Entre de novo com a sua senha.");
    }

    /** Quanto "esqueci" demora, no minimo: bem mais que o trabalho de criar o link. */
    static final long ESQUECI_MILISSEGUNDOS = 400;

    /**
     * Sempre 204, exista a conta ou nao, e sempre no mesmo tempo: criar o link leva mais que nao achar a
     * conta, e a diferenca contaria quem tem conta. (O e-mail sai depois, em outra thread: ver CorreioSmtp.)
     */
    @PostMapping("/senha/esqueci")
    public ResponseEntity<Void> esqueci(@Valid @RequestBody PedidoDeEsqueci pedido, HttpServletRequest requisicao) throws InterruptedException {
        long fim = System.nanoTime() + ESQUECI_MILISSEGUNDOS * 1_000_000;
        senhas.esqueci(pedido.identificador(), FiltroDoBff.ipDoCliente(requisicao));
        while (System.nanoTime() < fim) {
            Thread.sleep(Math.max(1, (fim - System.nanoTime()) / 1_000_000));
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/senha/redefinir")
    public ResponseEntity<?> redefinir(@Valid @RequestBody PedidoDeRedefinicao pedido, HttpServletRequest requisicao) {
        return switch (senhas.redefinir(pedido.convite(), pedido.senha(), pedido.codigo(), FiltroDoBff.ipDoCliente(requisicao))) {
            case FEITA -> ResponseEntity.noContent().build();
            case INVALIDA -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problema(HttpStatus.UNAUTHORIZED, "Link inválido",
                    "O link é inválido, já foi usado ou venceu. Peça outro em \"Esqueci minha senha\"."));
            case PRECISA_CODIGO -> {
                ProblemDetail p = problema(HttpStatus.UNPROCESSABLE_ENTITY, "Informe o código", "Esta conta tem o app autenticador (2FA): "
                        + "informe o código dele.");
                p.setProperty("precisaCodigo", true);
                yield ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(p);
            }
            case CODIGO_ERRADO -> {
                ProblemDetail p = problema(HttpStatus.UNPROCESSABLE_ENTITY, "Código inválido", "O código do app autenticador não confere.");
                p.setProperty("precisaCodigo", true);
                yield ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(p);
            }
            case IP_BLOQUEADO -> responder(new ServicoDeLogin.IpBloqueado(60), "");
        };
    }

    /** Aceita o convite criando uma senha (em vez de uma passkey). */
    @PostMapping("/convite/senha")
    public ResponseEntity<?> aceitarConviteComSenha(@Valid @RequestBody ConviteComSenha pedido, HttpServletRequest requisicao) {
        return responder(senhas.aceitarConvite(pedido.convite(), pedido.senha(), FiltroDoBff.ipDoCliente(requisicao)),
                "Convite inválido, já usado ou vencido.");
    }

    // ---- senha, 2FA, identificadores e computadores de confianca (com token) ---------------------

    /** Cria ou troca a senha. 204; senha atual errada: 422. As outras sessoes caem. */
    @PostMapping("/senha")
    public ResponseEntity<?> definirSenha(@Valid @RequestBody NovaSenha pedido, HttpServletRequest requisicao) {
        if (!senhas.definirSenha(sessao(requisicao), pedido.atual(), pedido.nova(), FiltroDoBff.ipDoCliente(requisicao))) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Senha atual incorreta", "A senha atual não confere."));
        }
        return ResponseEntity.noContent().build();
    }

    /** Confirmar com a senha (e o codigo do 2FA, se ativo) antes de operacao sensivel. 204; recusa: 422. */
    @PostMapping("/confirmar/senha")
    public ResponseEntity<?> confirmarComSenha(@Valid @RequestBody ConfirmacaoComSenha pedido, HttpServletRequest requisicao) {
        return switch (senhas.confirmar(sessao(requisicao), pedido.senha(), pedido.codigo(), FiltroDoBff.ipDoCliente(requisicao))) {
            case ServicoDeLogin.Recusado x -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Não confirmado", "Senha ou código do app autenticador inválido."));
            case ServicoDeLogin.IpBloqueado b -> responder(b, "");
            default -> ResponseEntity.noContent().build();
        };
    }

    @PostMapping("/2fa/iniciar")
    public ServicoDeSenha.Configuracao2fa iniciar2fa(HttpServletRequest requisicao) {
        return senhas.iniciar2fa(sessao(requisicao));
    }

    /** 204 (ou 200 com o token novo, para quem estava so com a sessao de ativar o 2FA); codigo errado: 422. */
    @PostMapping("/2fa/ativar")
    public ResponseEntity<?> ativar2fa(@Valid @RequestBody CodigoDoApp pedido, HttpServletRequest requisicao) {
        ServicoDeSenha.Ativacao a = senhas.ativar2fa(sessao(requisicao), pedido.codigo(), FiltroDoBff.ipDoCliente(requisicao));
        if (!a.ativado()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Código inválido", "O código não confere. Confira se o relógio do celular está certo e digite o código atual."));
        }
        return a.tokenNovo() == null ? ResponseEntity.noContent().build()
                : responder(new ServicoDeLogin.Entrou(a.tokenNovo(), null), "");
    }

    @PostMapping("/2fa/desativar")
    public ResponseEntity<?> desativar2fa(@Valid @RequestBody CodigoDoApp pedido, HttpServletRequest requisicao) {
        if (!senhas.desativar2fa(sessao(requisicao), pedido.codigo(), FiltroDoBff.ipDoCliente(requisicao))) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Código inválido", "O código do app autenticador não confere."));
        }
        return ResponseEntity.noContent().build();
    }

    /** Perdeu o app autenticador: so com a sessao de um codigo de recuperacao (senao 403). */
    @PostMapping("/2fa/perdi")
    public ResponseEntity<Void> perdiO2fa(HttpServletRequest requisicao) {
        senhas.perdeuOApp(sessao(requisicao), FiltroDoBff.ipDoCliente(requisicao));
        return ResponseEntity.noContent().build();
    }

    @org.springframework.web.bind.annotation.PutMapping("/identificadores")
    public Usuarios.Identificadores mudarIdentificadores(@Valid @RequestBody NovosIdentificadores pedido, HttpServletRequest requisicao) {
        return senhas.mudarIdentificadores(sessao(requisicao), pedido.nomeUsuario(), pedido.celular(), pedido.loginPorCelular(),
                FiltroDoBff.ipDoCliente(requisicao));
    }

    @GetMapping("/dispositivos")
    public List<Map<String, Object>> dispositivos(HttpServletRequest requisicao) {
        return senhas.dispositivosDe(sessao(requisicao));
    }

    @DeleteMapping("/dispositivos/{id}")
    public ResponseEntity<Void> revogarDispositivo(@PathVariable long id, HttpServletRequest requisicao) {
        senhas.revogarDispositivo(sessao(requisicao), id, FiltroDoBff.ipDoCliente(requisicao));
        return ResponseEntity.noContent().build();
    }

    // ---- com token ---------------------------------------------------------------------------

    @GetMapping("/passkeys")
    public List<Map<String, Object>> passkeys(HttpServletRequest requisicao) {
        return servico.passkeysDe(sessao(requisicao));
    }

    /** O que aconteceu na conta (entradas, recusas, mudancas de seguranca), do mais novo ao mais antigo. */
    @GetMapping("/atividade")
    public List<LogDeSeguranca.Atividade> atividade(HttpServletRequest requisicao) {
        return servico.atividadeDe(sessao(requisicao));
    }

    @PostMapping("/passkeys/opcoes")
    public Map<String, Object> opcoesDeNovaPasskey(HttpServletRequest requisicao) {
        return Map.of("publicKey", servico.opcoesDeNovaPasskey(sessao(requisicao)));
    }

    @PostMapping("/passkeys")
    public ResponseEntity<?> novaPasskey(@Valid @RequestBody NovaPasskey pedido, HttpServletRequest requisicao) {
        return servico.novaPasskey(sessao(requisicao), pedido.credencial().toString(), pedido.nome().strip(), FiltroDoBff.ipDoCliente(requisicao))
                .<ResponseEntity<?>>map(id -> ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id, "nome", pedido.nome().strip())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Passkey não cadastrada", "A resposta do aparelho não pôde ser verificada. Tente de novo.")));
    }

    @DeleteMapping("/passkeys/{id}")
    public ResponseEntity<Void> removerPasskey(@PathVariable long id, HttpServletRequest requisicao) {
        servico.removerPasskey(sessao(requisicao), id, FiltroDoBff.ipDoCliente(requisicao));
        return ResponseEntity.noContent().build();
    }

    /** Gera codigos novos (os anteriores deixam de valer). Mostrados uma unica vez. */
    @PostMapping("/codigos-de-recuperacao")
    public Map<String, Object> novosCodigos(HttpServletRequest requisicao) {
        return Map.of("codigos", servico.novosCodigos(sessao(requisicao), FiltroDoBff.ipDoCliente(requisicao)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> sair(HttpServletRequest requisicao) {
        servico.sair(sessao(requisicao), FiltroDoBff.ipDoCliente(requisicao));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sair-de-todos")
    public ResponseEntity<Void> sairDeTodos(HttpServletRequest requisicao) {
        servico.sairDeTodos(sessao(requisicao), FiltroDoBff.ipDoCliente(requisicao));
        return ResponseEntity.noContent().build();
    }

    /** Quem esta logado, em qual empresa, com quais permissoes nela, e se e administrador da plataforma. */
    @GetMapping("/eu")
    public Eu eu(HttpServletRequest requisicao) {
        Tokens.Sessao s = sessao(requisicao);
        return new Eu(s.usuarioId(), s.pessoaId(), s.escopo(), utc(s.expiraEm()), utc(s.expiraAbsolutoEm()), s.empresaId(),
                autorizacao.permissoesDoPedido(), autorizacao.ehAdminPlataforma(s.usuarioId()), termos.temPendencia(s.usuarioId()),
                senhas.faltaO2fa(s), senhas.conta(s.usuarioId()));
    }

    /** As empresas em que o usuario entra, com o cargo em cada uma. */
    @GetMapping("/empresas")
    public java.util.List<br.com.kawashi.banco.autorizacao.Autorizacao.Vinculo> empresas(HttpServletRequest requisicao) {
        return autorizacao.vinculosAtivos(sessao(requisicao).usuarioId());
    }

    /** Prende a sessao a uma empresa: devolve um token NOVO (o atual deixa de valer). */
    @PostMapping("/empresa")
    public ResponseEntity<?> escolherEmpresa(@Valid @RequestBody EscolhaDeEmpresa pedido, HttpServletRequest requisicao) {
        return responder(servico.escolherEmpresa(sessao(requisicao), pedido.empresaId(), FiltroDoBff.ipDoCliente(requisicao)), "");
    }

    /**
     * Confirmar com a passkey antes de operacao sensivel (o 403 "Confirme com sua passkey"): o
     * desafio, preso a quem esta logado, com so as passkeys dele.
     */
    @PostMapping("/confirmar/opcoes")
    public ResponseEntity<?> opcoesDeConfirmacao(HttpServletRequest requisicao) {
        return responder(servico.opcoesDeConfirmacao(sessao(requisicao), FiltroDoBff.ipDoCliente(requisicao)), "");
    }

    /** 204: a sessao fica confirmada por CONFIRMACAO_MINUTOS. Recusa: 422 (e nao 401: a sessao continua). */
    @PostMapping("/confirmar")
    public ResponseEntity<?> confirmar(@Valid @RequestBody PedidoDeLogin pedido, HttpServletRequest requisicao) {
        ServicoDeLogin.Resultado r = servico.confirmar(sessao(requisicao), pedido.credencial().toString(), FiltroDoBff.ipDoCliente(requisicao));
        return switch (r) {
            case ServicoDeLogin.Recusado x -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Não confirmado", "A passkey não pôde ser confirmada. Use uma passkey desta conta."));
            case ServicoDeLogin.IpBloqueado b -> responder(b, "");
            default -> ResponseEntity.noContent().build();
        };
    }

    /** Convites de outras empresas para quem esta logado (aceitar da acesso a ela; nada muda sem aceitar). */
    @GetMapping("/convites-de-vinculo")
    public List<br.com.kawashi.banco.autorizacao.ConvitesDeVinculo.ConviteParaMim> convitesParaMim(HttpServletRequest requisicao) {
        return convitesDeVinculo.paraMim(sessao(requisicao).usuarioId());
    }

    /** Aceita: o acesso a empresa passa a existir; depois e escolher a empresa (/api/auth/empresa). */
    @PostMapping("/convites-de-vinculo/{conviteId}/aceitar")
    public ResponseEntity<Void> aceitarConviteDeVinculo(@PathVariable long conviteId, HttpServletRequest requisicao) {
        convitesDeVinculo.aceitar(sessao(requisicao).usuarioId(), conviteId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/convites-de-vinculo/{conviteId}/recusar")
    public ResponseEntity<Void> recusarConviteDeVinculo(@PathVariable long conviteId, HttpServletRequest requisicao) {
        convitesDeVinculo.recusar(sessao(requisicao).usuarioId(), conviteId);
        return ResponseEntity.noContent().build();
    }

    /** Os termos de uso e a politica de privacidade vigentes, com o texto e se o usuario ja aceitou cada um. */
    @GetMapping("/termos")
    public List<Termos.Termo> termosVigentes(HttpServletRequest requisicao) {
        return termos.vigentes(sessao(requisicao).usuarioId());
    }

    /** Aceita versoes VIGENTES dos termos (ids de GET /termos). Id antigo ou desconhecido: 422, nada gravado. */
    @PostMapping("/termos/aceite")
    public ResponseEntity<?> aceitarTermos(@Valid @RequestBody AceiteDeTermos pedido, HttpServletRequest requisicao) {
        Tokens.Sessao s = sessao(requisicao);
        if (!termos.aceitar(s.usuarioId(), pedido.termos(), FiltroDoBff.ipDoCliente(requisicao))) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problema(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Termo inválido", "Aceite as versões vigentes dos termos (elas podem ter mudado: recarregue)."));
        }
        return ResponseEntity.ok(Map.of("termosPendentes", termos.temPendencia(s.usuarioId())));
    }

    // ---- apoio ---------------------------------------------------------------------------------

    private static ResponseEntity<?> responder(ServicoDeLogin.Resultado resultado, String mensagemDeRecusa) {
        return switch (resultado) {
            case ServicoDeLogin.Opcoes o -> ResponseEntity.ok(Map.of("publicKey", o.publicKey()));
            case ServicoDeLogin.Entrou e -> ResponseEntity.ok(new RespostaDoLogin(e.token().token(), "Bearer", e.token().escopo(),
                    utc(e.token().expiraEm()), utc(e.token().expiraAbsolutoEm()), e.codigosDeRecuperacao(), e.dispositivo()));
            case ServicoDeLogin.SegundoFator s when !s.codigoErrado() -> ResponseEntity.ok(Map.of("segundoFator", true, "desafio", s.desafio()));
            case ServicoDeLogin.SegundoFator s -> {
                ProblemDetail p = problema(HttpStatus.UNPROCESSABLE_ENTITY, "Código inválido",
                        "O código não confere. Digite o código que está aparecendo agora no app.");
                p.setProperty("segundoFator", true);
                p.setProperty("desafio", s.desafio());
                yield ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(p);
            }
            case ServicoDeLogin.Recusado r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header("WWW-Authenticate", "Bearer realm=\"kawashi\"")
                    .body(problema(HttpStatus.UNAUTHORIZED, "Não autenticado", mensagemDeRecusa));
            case ServicoDeLogin.IpBloqueado b -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", String.valueOf(b.segundos()))
                    .body(problema(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas",
                            "Muitas tentativas com falha vindas deste endereço. Tente de novo mais tarde."));
        };
    }

    /** O banco grava as horas do login em UTC (13_schema_login.sql); aqui ganham o fuso explicito. */
    private static OffsetDateTime utc(LocalDateTime emUtc) {
        return emUtc.atOffset(ZoneOffset.UTC);
    }

    private static Tokens.Sessao sessao(HttpServletRequest requisicao) {
        // O filtro garante a sessao em todo caminho daqui que nao e uma cerimonia sem token.
        return SessaoAtual.de(requisicao).orElseThrow(() -> new IllegalStateException("Pedido sem sessão depois do filtro."));
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }
}
