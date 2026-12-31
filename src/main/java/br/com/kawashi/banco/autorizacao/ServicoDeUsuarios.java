package br.com.kawashi.banco.autorizacao;

import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.kawashi.banco.compartilhado.erros.AcessoNegadoException;
import br.com.kawashi.banco.compartilhado.erros.ConflitoException;
import br.com.kawashi.banco.compartilhado.erros.RecursoNaoEncontradoException;
import br.com.kawashi.banco.compartilhado.erros.RegraDeNegocioException;
import br.com.kawashi.banco.login.SchemasDoLogin;
import br.com.kawashi.banco.login.SessaoAtual;
import br.com.kawashi.banco.login.Tokens;
import br.com.kawashi.banco.login.Usuarios;
import br.com.kawashi.banco.pessoa.Pessoa;
import br.com.kawashi.banco.pessoa.PessoaService;

/**
 * Usuarios e cargos DENTRO da empresa da sessao: o ADMINISTRADOR dela, e quem ele liberou para cuidar dos
 * usuarios (USUARIO_GERENCIAR) ou dos cargos (PERFIL_GERENCIAR). Quem nao e ADMINISTRADOR so mexe nos cargos
 * ao alcance do dele e em quem os tem ({@link Autorizacao#cargosAoAlcance}): nunca no proprio.
 * Toda mudanca de cargo e de permissao vai para o LOG_PERMISSAO pelos gatilhos do banco, com
 * "USUARIO:&lt;id&gt;" de quem fez. Regras que o banco tambem garante: o alcance acima; so o ADMINISTRADOR da ou
 * tira as liberacoes; pelo menos um administrador ativo; perfil da mesma empresa; o ADMINISTRADOR tem todas
 * as permissoes e nao se edita.
 */
@Service
@Transactional
public class ServicoDeUsuarios {

    /** O que o administrador fica sabendo: so para onde foi (mascarado). Nunca o segredo do convite. */
    public record Enviado(String enviadoPara) {
    }

    private final JdbcTemplate jdbc;
    private final SchemasDoLogin schemas;
    private final Autorizacao autorizacao;
    private final Usuarios usuarios;
    private final PessoaService pessoas;
    private final Tokens tokens;
    private final br.com.kawashi.banco.email.Avisos avisos;
    private final ConvitesDeVinculo convitesDeVinculo;

    public ServicoDeUsuarios(JdbcTemplate jdbc, SchemasDoLogin schemas, Autorizacao autorizacao, Usuarios usuarios,
            PessoaService pessoas, Tokens tokens, br.com.kawashi.banco.email.Avisos avisos, ConvitesDeVinculo convitesDeVinculo) {
        this.convitesDeVinculo = convitesDeVinculo;
        this.avisos = avisos;
        this.jdbc = jdbc;
        this.schemas = schemas;
        this.autorizacao = autorizacao;
        this.usuarios = usuarios;
        this.pessoas = pessoas;
        this.tokens = tokens;
    }

    // ---- usuarios ------------------------------------------------------------------------------

    /** Quem cuida dos acessos ve o nome de todos os usuarios; o cargo do cadastro, so com PESSOA_FUNCAO_LER, como nas pessoas. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listar() {
        long empresa = empresa();
        boolean veCargo = autorizacao.pode(Permissoes.PESSOA_FUNCAO_LER);
        Set<Long> aoAlcance = autorizacao.cargosAoAlcance();
        return jdbc.query("SELECT v.USUARIO_ID, v.NOME, v.CARGO, v.PERFIL, v.ATIVO, v.PASSKEYS_ATIVAS, v.ULTIMO_LOGIN_EM,"
                + " CASE WHEN u.SENHA_HASH IS NULL THEN 0 ELSE 1 END, CASE WHEN u.TOTP_ATIVADO_EM IS NULL THEN 0 ELSE 1 END, u.PESSOA_ID, ue.PERFIL_ID FROM "
                + schemas.login("V_USUARIO_ACESSOS") + " v JOIN " + schemas.login("USUARIO") + " u ON u.ID = v.USUARIO_ID JOIN "
                + schemas.login("USUARIO_EMPRESA") + " ue ON ue.USUARIO_ID = v.USUARIO_ID AND ue.EMPRESA_ID = v.EMPRESA_ID"
                + " WHERE v.EMPRESA_ID = ? ORDER BY v.NOME, v.USUARIO_ID", (r, n) -> {
                    Map<String, Object> u = new LinkedHashMap<>();
                    u.put("usuarioId", r.getLong(1));
                    u.put("pessoaId", r.getLong(10));
                    u.put("nome", r.getString(2));
                    u.put("cargo", veCargo ? r.getString(3) : null);
                    u.put("ocultos", veCargo ? List.of() : List.of("cargo"));
                    u.put("perfil", r.getString(4));
                    u.put("aoAlcance", aoAlcance.contains(r.getLong(11)));  // quem pergunta pode mexer nesta pessoa?
                    u.put("ativo", r.getBoolean(5));
                    u.put("passkeysAtivas", r.getInt(6));
                    u.put("ultimoLoginEm", r.getTimestamp(7) == null ? null : r.getTimestamp(7).toLocalDateTime().atOffset(ZoneOffset.UTC));
                    u.put("temSenha", r.getInt(8) == 1);
                    u.put("doisFatores", r.getInt(9) == 1);
                    return u;
                }, empresa);
    }

    /**
     * Cria o usuario de uma pessoa DESTA empresa, ja com o cargo (ao alcance de quem cria), e manda o convite para o e-mail
     * dele. A resposta e SEMPRE a mesma ("enviado para j***@dominio"), exista ou nao conta com esse
     * e-mail: se ja existe (em qualquer empresa), nenhum usuario e criado: vira um convite de
     * vinculo (ConvitesDeVinculo), que o dono do e-mail aceita ou recusa. Assim o administrador nao descobre quem usa o sistema em outras empresas.
     */
    public Enviado criar(long pessoaId, String email, long perfilId) {
        long empresa = empresa();
        Pessoa pessoa = pessoas.buscar(pessoaId);  // de outra empresa: 404
        if (!pessoa.isAtiva()) {
            throw new RegraDeNegocioException("A pessoa " + pessoaId + " está inativa.");
        }
        Long jaTem = jdbc.queryForObject("SELECT COUNT(*) FROM " + schemas.login("USUARIO") + " WHERE PESSOA_ID = ?", Long.class, pessoaId);
        if (jaTem != null && jaTem > 0) {
            throw new ConflitoException("A pessoa " + pessoaId + " já tem usuário.");
        }
        exigirPerfilDaEmpresa(perfilId, empresa, true);
        exigirCargoAoAlcance(perfilId);
        String quem = SessaoAtual.quemNoLog();
        String ip = SessaoAtual.ipDoPedido();
        java.util.Optional<Long> dono = usuarios.porEmail(email);
        if (dono.isPresent()) {
            // Ja tem conta (em outra empresa): vira um convite de vinculo, que so vale se a pessoa aceitar.
            return new Enviado(convitesDeVinculo.convidar(empresa, email, perfilId));
        }
        Usuarios.Criado criado = usuarios.criar(pessoaId, email, quem, true);
        autorizacao.vincular(criado.usuarioId(), empresa, perfilId, quem);
        return new Enviado(avisos.convite(criado.usuarioId(), criado.convite(), "CADASTRO", ip));
    }

    /** Troca o cargo: o de antes e o novo ao alcance de quem troca. O banco recusa (422) se faltar administrador. */
    public void trocarPerfil(long usuarioId, long perfilId) {
        long empresa = empresa();
        exigirPerfilDaEmpresa(perfilId, empresa, true);
        exigirPessoaAoAlcance(usuarioId, empresa);
        exigirCargoAoAlcance(perfilId);
        int mudou = jdbc.update("UPDATE " + schemas.login("USUARIO_EMPRESA") + " SET PERFIL_ID = ?, ATUALIZADO_POR = ?"
                + " WHERE USUARIO_ID = ? AND EMPRESA_ID = ?", perfilId, SessaoAtual.quemNoLog(), usuarioId, empresa);
        if (mudou == 0) {
            throw new RecursoNaoEncontradoException("Usuário", usuarioId);
        }
    }

    /** Tira o acesso a esta empresa (as sessoes dele nela caem na hora). Nada e apagado. */
    public void desativar(long usuarioId) {
        long empresa = empresa();
        exigirPessoaAoAlcance(usuarioId, empresa);
        mudarSituacao(usuarioId, empresa, false);
        tokens.revogarDaEmpresa(usuarioId, empresa, "VINCULO_DESATIVADO");
    }

    public void reativar(long usuarioId) {
        exigirPessoaAoAlcance(usuarioId, empresa());
        mudarSituacao(usuarioId, empresa(), true);
    }

    /**
     * Convite novo para quem perdeu as passkeys e os codigos. Quem usa o convite cadastra uma
     * passkey ou cria uma senha NA CONTA do usuario, que e a mesma em todas as empresas dele: entao so
     * vale para conta que e SO desta empresa. Por isso:
     * <ul>
     *   <li>a pessoa do usuario e desta empresa, com vinculo ATIVO nela;</li>
     *   <li>nenhum vinculo (ativo ou nao) com outra empresa: senao o administrador daqui entraria
     *       como ele na outra;</li>
     *   <li>nao e administrador da plataforma;</li>
     *   <li>o cargo dela esta ao alcance de quem pede.</li>
     * </ul>
     * Fora disso, so a equipe da plataforma (criar-usuario.ps1) resolve. Os convites pendentes do
     * usuario deixam de valer ({@code Convites.criar}). O segredo vai para o e-mail da conta; quem pediu
     * recebe so o endereco mascarado.
     */
    public String novoConvite(long usuarioId) {
        long empresa = empresa();
        Long daEmpresa = jdbc.queryForObject("SELECT COUNT(*) FROM " + schemas.login("USUARIO") + " u JOIN PESSOA p ON p.ID = u.PESSOA_ID"
                + " JOIN " + schemas.login("USUARIO_EMPRESA") + " ue ON ue.USUARIO_ID = u.ID AND ue.EMPRESA_ID = p.EMPRESA_ID AND ue.ATIVO"
                + " WHERE u.ID = ? AND p.EMPRESA_ID = ?", Long.class, usuarioId, empresa);
        if (daEmpresa == null || daEmpresa == 0) {
            throw new RecursoNaoEncontradoException("Usuário", usuarioId);
        }
        exigirPessoaAoAlcance(usuarioId, empresa);
        Long foraDaqui = jdbc.queryForObject("SELECT (SELECT COUNT(*) FROM " + schemas.login("USUARIO_EMPRESA")
                + " WHERE USUARIO_ID = ? AND EMPRESA_ID <> ?) + (SELECT COUNT(*) FROM " + schemas.login("ADMIN_PLATAFORMA")
                + " WHERE USUARIO_ID = ?) FROM DUAL", Long.class, usuarioId, empresa, usuarioId);
        if (foraDaqui != null && foraDaqui > 0) {
            throw new RegraDeNegocioException("Este usuário tem acesso além desta empresa: o convite novo só pode ser feito pela equipe "
                    + "da plataforma.");
        }
        String segredo = usuarios.novoConvite(usuarioId, SessaoAtual.quemNoLog(), true);
        return avisos.convite(usuarioId, segredo, "NOVA_PASSKEY", SessaoAtual.ipDoPedido());
    }

    /**
     * Convida quem JA tem conta (em outra empresa) para trabalhar nesta, com o cargo. Mesma resposta
     * sempre; ver ConvitesDeVinculo.
     */
    public Enviado convidarParaEmpresa(String email, long perfilId) {
        long empresa = empresa();
        exigirPerfilDaEmpresa(perfilId, empresa, true);
        exigirCargoAoAlcance(perfilId);  // o convite ja da o cargo
        return new Enviado(convitesDeVinculo.convidar(empresa, email, perfilId));
    }

    @Transactional(readOnly = true)
    public List<ConvitesDeVinculo.ConviteDaEmpresa> convitesDaEmpresa() {
        return convitesDeVinculo.daEmpresa(empresa());
    }

    public void cancelarConvite(long conviteId) {
        long empresa = empresa();
        jdbc.queryForList("SELECT PERFIL_ID FROM " + schemas.login("CONVITE_VINCULO") + " WHERE ID = ? AND EMPRESA_ID = ?", Long.class,
                conviteId, empresa).forEach(this::exigirCargoAoAlcance);
        convitesDeVinculo.cancelar(empresa, conviteId);
    }

    /** O LOG_PERMISSAO desta empresa: quem mudou o cargo de quem, quando, de qual para qual. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> historico() {
        return jdbc.query("SELECT ORDEM, EVENTO, USUARIO_ID, PERFIL_ANTERIOR, PERFIL_NOVO, PERMISSAO, FEITO_POR, DATA_HORA FROM "
                + schemas.log("LOG_PERMISSAO") + " WHERE EMPRESA_ID = ? ORDER BY ORDEM DESC FETCH FIRST 200 ROWS ONLY", (r, n) -> {
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("ordem", r.getLong(1));
                    e.put("evento", r.getString(2));
                    e.put("usuarioId", r.getObject(3, Long.class));
                    e.put("de", r.getString(4));
                    e.put("para", r.getString(5));
                    e.put("permissao", r.getString(6));
                    e.put("feitoPor", r.getString(7));
                    e.put("dataHora", r.getTimestamp(8).toLocalDateTime().atOffset(ZoneOffset.UTC));
                    return e;
                }, empresa());
    }

    // ---- perfis --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Map<String, Object>> perfis() {
        long empresa = empresa();
        List<String> todas = codigosDePermissao();
        Set<Long> aoAlcance = autorizacao.cargosAoAlcance();
        return jdbc.query("SELECT p.ID, p.NOME, p.DESCRICAO, p.FIXO, p.ATIVO, (SELECT COUNT(*) FROM " + schemas.login("USUARIO_EMPRESA")
                + " ue WHERE ue.PERFIL_ID = p.ID AND ue.ATIVO) FROM " + schemas.login("PERFIL") + " p WHERE p.EMPRESA_ID = ?"
                + " ORDER BY p.FIXO DESC, p.NOME", (r, n) -> {
                    Map<String, Object> p = new LinkedHashMap<>();
                    long id = r.getLong(1);
                    boolean fixo = r.getBoolean(4);
                    p.put("id", id);
                    p.put("nome", r.getString(2));
                    p.put("descricao", r.getString(3));
                    p.put("fixo", fixo);
                    p.put("ativo", r.getBoolean(5));
                    p.put("usuariosAtivos", r.getLong(6));
                    p.put("aoAlcance", aoAlcance.contains(id));  // quem pergunta pode dar, tirar e editar este cargo?
                    p.put("permissoes", fixo ? todas : permissoesDoPerfil(id));
                    return p;
                }, empresa);
    }

    /** A lista de permissoes; {@code possoDar}: quem pergunta pode po-la num cargo. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> permissoes() {
        boolean administrador = autorizacao.ehAdministrador();
        Set<String> minhas = autorizacao.permissoesDoPedido();
        return jdbc.query("SELECT CODIGO, DESCRICAO, SO_ADMIN_LIBERA FROM " + schemas.login("PERMISSAO") + " ORDER BY CODIGO", (r, n) -> {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("codigo", r.getString(1));
            p.put("descricao", r.getString(2));
            p.put("soAdministradorLibera", r.getBoolean(3));
            p.put("possoDar", administrador || !r.getBoolean(3) && minhas.contains(r.getString(1)));
            return p;
        });
    }

    public long criarPerfil(String nome, String descricao, List<String> permissoes) {
        long empresa = empresa();
        String limpo = nomeDePerfil(nome);
        exigirNomeLivre(empresa, limpo, null);
        Set<String> pedidas = validarPermissoes(permissoes);
        return autorizacao.criarPerfil(empresa, limpo, descricao, List.copyOf(pedidas), SessaoAtual.quemNoLog());
    }

    /** Deixa o perfil com exatamente estas permissoes (as que saem sao desativadas, nunca apagadas). */
    public void definirPermissoes(long perfilId, List<String> permissoes) {
        long empresa = empresa();
        boolean fixo = exigirPerfilDaEmpresa(perfilId, empresa, false);
        if (fixo) {
            throw new RegraDeNegocioException("O ADMINISTRADOR tem todas as permissões e não se edita.");
        }
        exigirCargoAoAlcance(perfilId);
        Set<String> pedidas = validarPermissoes(permissoes);
        String quem = SessaoAtual.quemNoLog();
        for (String codigo : codigosDePermissao()) {
            boolean quer = pedidas.contains(codigo);
            List<Boolean> atual = jdbc.query("SELECT pp.ATIVO FROM " + schemas.login("PERFIL_PERMISSAO") + " pp JOIN "
                    + schemas.login("PERMISSAO") + " pm ON pm.ID = pp.PERMISSAO_ID WHERE pp.PERFIL_ID = ? AND pm.CODIGO = ?",
                    (r, n) -> r.getBoolean(1), perfilId, codigo);
            if (atual.isEmpty()) {
                if (quer) {
                    jdbc.update("INSERT INTO " + schemas.login("PERFIL_PERMISSAO") + " (PERFIL_ID, PERMISSAO_ID, ATUALIZADO_POR)"
                            + " SELECT ?, ID, ? FROM " + schemas.login("PERMISSAO") + " WHERE CODIGO = ?", perfilId, quem, codigo);
                }
            } else if (atual.get(0) != quer) {
                jdbc.update("UPDATE " + schemas.login("PERFIL_PERMISSAO") + " SET ATIVO = ?, ATUALIZADO_POR = ? WHERE PERFIL_ID = ?"
                        + " AND PERMISSAO_ID = (SELECT ID FROM " + schemas.login("PERMISSAO") + " WHERE CODIGO = ?)", quer, quem, perfilId, codigo);
            }
        }
    }

    /**
     * Troca o nome e a descricao do perfil. O vinculo aponta para o id: quem tem o cargo continua com
     * ele, e o LOG_PERMISSAO guarda o nome de antes e o de depois.
     */
    public void alterarPerfil(long perfilId, String nome, String descricao) {
        long empresa = empresa();
        exigirPerfilEditavel(perfilId, empresa);
        String limpo = nomeDePerfil(nome);
        exigirNomeLivre(empresa, limpo, perfilId);
        jdbc.update("UPDATE " + schemas.login("PERFIL") + " SET NOME = ?, DESCRICAO = ?, ATUALIZADO_POR = ? WHERE ID = ? AND EMPRESA_ID = ?",
                limpo, descricao == null || descricao.isBlank() ? null : descricao.strip(), SessaoAtual.quemNoLog(), perfilId, empresa);
    }

    /**
     * Desativa ou reativa o perfil. Em uso, nao desativa: quem garante, ate com um cargo dado no mesmo
     * instante, e o banco (PERFIL_EM_USO_TRG); a conferencia daqui so da a mensagem com a quantidade.
     */
    public void mudarSituacaoDoPerfil(long perfilId, boolean ativo) {
        long empresa = empresa();
        exigirPerfilEditavel(perfilId, empresa);
        if (!ativo) {
            Long emUso = jdbc.queryForObject("SELECT COUNT(*) FROM " + schemas.login("USUARIO_EMPRESA") + " WHERE PERFIL_ID = ? AND ATIVO",
                    Long.class, perfilId);
            if (emUso != null && emUso > 0) {
                throw new RegraDeNegocioException((emUso == 1 ? "1 pessoa tem" : emUso + " pessoas têm") + " este cargo: dê outro a "
                        + (emUso == 1 ? "ela" : "elas") + " antes de desativar.");
            }
        }
        jdbc.update("UPDATE " + schemas.login("PERFIL") + " SET ATIVO = ?, ATUALIZADO_POR = ? WHERE ID = ? AND EMPRESA_ID = ?",
                ativo, SessaoAtual.quemNoLog(), perfilId, empresa);
    }

    // ---- apoio ---------------------------------------------------------------------------------

    private static String nomeDePerfil(String nome) {
        return nome.strip().toUpperCase(java.util.Locale.ROOT);
    }

    /** O nome e unico na empresa, contando os desativados. {@code menosEste}: o proprio perfil, ao renomear. */
    private void exigirNomeLivre(long empresa, String nome, Long menosEste) {
        autorizacao.perfilPorNome(empresa, nome).filter(id -> !id.equals(menosEste)).ifPresent(id -> {
            throw new ConflitoException("Já existe o perfil " + nome + " nesta empresa (veja também os desativados).");
        });
    }

    private void exigirPerfilEditavel(long perfilId, long empresa) {
        if (exigirPerfilDaEmpresa(perfilId, empresa, false)) {
            throw new RegraDeNegocioException("O ADMINISTRADOR é fixo: não muda de nome nem é desativado.");
        }
        exigirCargoAoAlcance(perfilId);
    }

    /** 403 se o cargo pode mais do que o de quem pede (ou tem uma liberacao): so o ADMINISTRADOR mexe nele. */
    private void exigirCargoAoAlcance(long perfilId) {
        if (!autorizacao.cargosAoAlcance().contains(perfilId)) {
            throw new AcessoNegadoException("Sem permissão",
                    "Este cargo pode mais do que o seu, ou cuida de acessos: só o ADMINISTRADOR da empresa mexe nele.");
        }
    }

    /** O mesmo, pelo cargo que a pessoa tem hoje. Ninguem alem do ADMINISTRADOR mexe no proprio acesso. */
    private void exigirPessoaAoAlcance(long usuarioId, long empresa) {
        List<Long> perfil = jdbc.queryForList("SELECT PERFIL_ID FROM " + schemas.login("USUARIO_EMPRESA") + " WHERE USUARIO_ID = ? AND EMPRESA_ID = ?",
                Long.class, usuarioId, empresa);
        if (perfil.isEmpty()) {
            throw new RecursoNaoEncontradoException("Usuário", usuarioId);
        }
        boolean euMesmo = SessaoAtual.doPedido().map(Tokens.Sessao::usuarioId).filter(id -> id == usuarioId).isPresent();
        if (euMesmo && !autorizacao.ehAdministrador()) {
            throw new AcessoNegadoException("Sem permissão", "Ninguém muda o próprio cargo nem o próprio acesso: peça ao ADMINISTRADOR da empresa.");
        }
        exigirCargoAoAlcance(perfil.get(0));
    }

    private static long empresa() {
        return Autorizacao.empresaDoPedido().orElseThrow(() -> new IllegalStateException("Pedido sem empresa depois do filtro."));
    }

    /** O perfil e desta empresa (senao 404). Devolve se e o fixo. */
    private boolean exigirPerfilDaEmpresa(long perfilId, long empresa, boolean precisaAtivo) {
        List<Boolean[]> achado = jdbc.query("SELECT FIXO, ATIVO FROM " + schemas.login("PERFIL") + " WHERE ID = ? AND EMPRESA_ID = ?",
                (r, n) -> new Boolean[] {r.getBoolean(1), r.getBoolean(2)}, perfilId, empresa);
        if (achado.isEmpty()) {
            throw new RecursoNaoEncontradoException("Perfil", perfilId);
        }
        if (precisaAtivo && !achado.get(0)[1]) {
            throw new RegraDeNegocioException("O perfil " + perfilId + " está desativado.");
        }
        return achado.get(0)[0];
    }

    private void mudarSituacao(long usuarioId, long empresa, boolean ativo) {
        int mudou = jdbc.update("UPDATE " + schemas.login("USUARIO_EMPRESA") + " SET ATIVO = ?, ATUALIZADO_POR = ?"
                + " WHERE USUARIO_ID = ? AND EMPRESA_ID = ?", ativo, SessaoAtual.quemNoLog(), usuarioId, empresa);
        if (mudou == 0) {
            throw new RecursoNaoEncontradoException("Usuário", usuarioId);
        }
    }

    private List<String> codigosDePermissao() {
        return jdbc.queryForList("SELECT CODIGO FROM " + schemas.login("PERMISSAO") + " ORDER BY CODIGO", String.class);
    }

    private List<String> permissoesDoPerfil(long perfilId) {
        return jdbc.queryForList("SELECT pm.CODIGO FROM " + schemas.login("PERFIL_PERMISSAO") + " pp JOIN " + schemas.login("PERMISSAO")
                + " pm ON pm.ID = pp.PERMISSAO_ID WHERE pp.PERFIL_ID = ? AND pp.ATIVO ORDER BY pm.CODIGO", String.class, perfilId);
    }

    /** Codigos que existem (422) e que quem pede pode dar: o ADMINISTRADOR, todos; os outros, so os que tem (403). */
    private Set<String> validarPermissoes(List<String> permissoes) {
        Map<String, Map<String, Object>> existentes = new LinkedHashMap<>();
        permissoes().forEach(p -> existentes.put((String) p.get("codigo"), p));
        Set<String> pedidas = new LinkedHashSet<>();
        for (String c : permissoes == null ? List.<String>of() : permissoes) {
            String codigo = c == null ? "" : c.strip();
            if (!existentes.containsKey(codigo)) {
                throw new RegraDeNegocioException("Permissão desconhecida: " + codigo + ".");
            }
            if (!(Boolean) existentes.get(codigo).get("possoDar")) {
                throw new AcessoNegadoException("Sem permissão", (Boolean) existentes.get(codigo).get("soAdministradorLibera")
                        ? "Só o ADMINISTRADOR da empresa dá ou tira a permissão " + codigo + "."
                        : "Você não pode dar a permissão " + codigo + ": o seu cargo não a tem.");
            }
            pedidas.add(codigo);
        }
        return pedidas;
    }
}
