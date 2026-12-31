package br.com.kawashi.banco.autorizacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import br.com.kawashi.banco.compartilhado.erros.RegraDoBanco;
import br.com.kawashi.banco.login.SchemasDoLogin;
import br.com.kawashi.banco.testes.Api;
import br.com.kawashi.banco.testes.GeradorDeDocumentos;
import br.com.kawashi.banco.testes.IntegracaoApi;
import br.com.kawashi.banco.testes.UsuarioDeTeste;

/**
 * O ADMINISTRADOR libera a um cargo da empresa (aqui, SOCIO) a gestao dos cargos, a dos usuarios, ou as
 * duas. So ele da ou tira a liberacao. Quem a recebe nao aumenta o proprio poder nem o de ninguem: so mexe
 * em cargos que nao podem mais do que o dele. A API confere e o banco confere de novo.
 */
@IntegracaoApi
class LiberacaoDeGestaoApiTest {

    /** O que o SOCIO ve nos testes: clientes, so o nome. Nao ve documento. */
    private static final String BASE = "\"PESSOA_LER\",\"PESSOA_GERENCIAR\",\"TIPO_CLIENTE\",\"TIPO_COLABORADOR\"";
    private static final String CARGOS = "\"PERFIL_GERENCIAR\"";
    private static final String USUARIOS = "\"USUARIO_GERENCIAR\"";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioDeTeste usuarios;
    @Autowired
    private Autorizacao autorizacao;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SchemasDoLogin schemas;

    private UsuarioDeTeste.Criado admin;
    private Api api;
    private UsuarioDeTeste.Criado joao;
    private long atendente;

    @BeforeEach
    void preparar() throws Exception {
        admin = usuarios.novo();
        api = usuarios.api(mvc, admin);
        atendente = criarCargo(api, "ATENDENTE", "\"PESSOA_LER\",\"TIPO_CLIENTE\"");
        joao = usuarios.naEmpresa(admin.empresaId(), "ATENDENTE");
    }

    @Test
    void soOAdministradorDaOuTiraALiberacao() throws Exception {
        UsuarioDeTeste.Criado socio = socio(CARGOS, USUARIOS);
        Api dele = usuarios.api(mvc, socio);
        long cargoSocio = perfil("SOCIO");
        long gerente = criarCargo(api, "GERENTE", BASE + "," + USUARIOS);

        for (String liberacao : List.of(CARGOS, USUARIOS)) {
            dele.post("/api/perfis", "{\"nome\":\"chefe\",\"permissoes\":[" + liberacao + "]}").andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value(containsString("Só o ADMINISTRADOR")));
            permissoes(dele, atendente, "\"PESSOA_LER\",\"TIPO_CLIENTE\"," + liberacao).andExpect(status().isForbidden());
        }
        permissoes(dele, gerente, BASE).andExpect(status().isForbidden());                      // tirar a de outro cargo
        permissoes(dele, cargoSocio, BASE).andExpect(status().isForbidden());                   // a do proprio
        permissoes(dele, cargoSocio, BASE + "," + CARGOS + "," + USUARIOS + ",\"DOCUMENTO_REVELAR\"").andExpect(status().isForbidden());
        dele.put("/api/perfis/" + gerente, "{\"nome\":\"outro\"}").andExpect(status().isForbidden());
        dele.post("/api/perfis/" + gerente + "/desativar").andExpect(status().isForbidden());

        // Fica no log quem liberou; tirar vale na hora, com a mesma sessao.
        assertThat(jdbc.queryForList("SELECT PERMISSAO || '|' || FEITO_POR FROM " + schemas.log("LOG_PERMISSAO") + " WHERE EMPRESA_ID = ?"
                + " AND EVENTO = 'PERMISSAO_ADICIONADA' AND PERFIL_NOVO = 'SOCIO'", String.class, admin.empresaId()))
                .contains("PERFIL_GERENCIAR|USUARIO:" + admin.usuarioId(), "USUARIO_GERENCIAR|USUARIO:" + admin.usuarioId());
        dele.get("/api/perfis").andExpect(status().isOk());
        permissoes(api, cargoSocio, BASE).andExpect(status().isNoContent());
        dele.get("/api/perfis").andExpect(status().isForbidden());
        dele.get("/api/usuarios").andExpect(status().isForbidden());
    }

    @Test
    void quemCuidaDosCargosSoMexeNosQueNaoPodemMaisDoQueODele() throws Exception {
        UsuarioDeTeste.Criado socio = socio(CARGOS);
        UsuarioDeTeste.Criado outroSocio = usuarios.naEmpresa(admin.empresaId(), "SOCIO");
        Api dele = usuarios.api(mvc, socio);
        long operador = perfil("OPERADOR");

        // Cria, edita e da um cargo com o que ele mesmo tem.
        long recepcao = criarCargo(dele, "RECEPCAO", "\"PESSOA_LER\",\"TIPO_COLABORADOR\"");
        dele.put("/api/perfis/" + recepcao, "{\"nome\":\"portaria\"}").andExpect(status().isNoContent());
        permissoes(dele, recepcao, "\"PESSOA_LER\",\"TIPO_CLIENTE\",\"TIPO_COLABORADOR\"").andExpect(status().isNoContent());
        trocar(dele, joao, recepcao).andExpect(status().isNoContent());
        trocar(dele, joao, atendente).andExpect(status().isNoContent());
        dele.post("/api/perfis/" + recepcao + "/desativar").andExpect(status().isNoContent());

        // Nao da o que nao tem, nem mexe em cargo que pode mais, nem no ADMINISTRADOR.
        permissoes(dele, atendente, "\"PESSOA_LER\",\"TIPO_CLIENTE\",\"PESSOA_DOCUMENTO_LER\"").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(containsString("o seu cargo não a tem")));
        permissoes(dele, operador, "").andExpect(status().isForbidden());
        dele.put("/api/perfis/" + operador, "{\"nome\":\"vendedor\"}").andExpect(status().isForbidden());
        trocar(dele, joao, operador).andExpect(status().isForbidden());
        trocar(dele, joao, perfil("ADMINISTRADOR")).andExpect(status().isForbidden());
        trocar(dele, joao, perfil("SOCIO")).andExpect(status().isForbidden());
        trocar(dele, admin, atendente).andExpect(status().isForbidden());
        trocar(dele, outroSocio, atendente).andExpect(status().isForbidden());
        // O proprio cargo, nem para menos.
        trocar(dele, socio, perfil("ADMINISTRADOR")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(containsString("próprio cargo")));
        trocar(dele, socio, atendente).andExpect(status().isForbidden());

        // As liberacoes sao separadas: cuidar dos cargos nao cria usuario nem tira acesso.
        dele.post("/api/usuarios/" + joao.usuarioId() + "/desativar").andExpect(status().isForbidden());
        dele.post("/api/usuarios/convites-de-vinculo", "{\"email\":\"x@teste.kawashi.invalid\",\"perfilId\":" + atendente + "}")
                .andExpect(status().isForbidden());

        // A tela sabe o que esta ao alcance de quem pergunta.
        dele.get("/api/perfis").andExpect(jsonPath("$[?(@.nome == 'ATENDENTE')].aoAlcance").value(true))
                .andExpect(jsonPath("$[?(@.nome == 'OPERADOR')].aoAlcance").value(false))
                .andExpect(jsonPath("$[?(@.nome == 'SOCIO')].aoAlcance").value(false))
                .andExpect(jsonPath("$[?(@.nome == 'ADMINISTRADOR')].aoAlcance").value(false));
        dele.get("/api/usuarios").andExpect(jsonPath("$[?(@.usuarioId == " + joao.usuarioId() + ")].aoAlcance").value(true))
                .andExpect(jsonPath("$[?(@.usuarioId == " + socio.usuarioId() + ")].aoAlcance").value(false));
        dele.get("/api/permissoes").andExpect(jsonPath("$[?(@.codigo == 'PESSOA_LER')].possoDar").value(true))
                .andExpect(jsonPath("$[?(@.codigo == 'PESSOA_DOCUMENTO_LER')].possoDar").value(false))
                .andExpect(jsonPath("$[?(@.codigo == 'PERFIL_GERENCIAR')].possoDar").value(false));
        api.get("/api/permissoes").andExpect(jsonPath("$[?(@.codigo == 'PERFIL_GERENCIAR')].possoDar").value(true));
    }

    @Test
    void quemCuidaDosUsuariosDaETiraAcessoSoDeQuemPodeMenosEQueNaoEEle() throws Exception {
        UsuarioDeTeste.Criado socio = socio(USUARIOS);
        Api dele = usuarios.api(mvc, socio);
        long pessoa = dele.criar("/api/empresas/" + admin.empresaId() + "/pessoas",
                Api.pessoaJson("COLABORADOR", GeradorDeDocumentos.cpf(), null, "Vendedora"));

        // A liberacao nao abre dado que o cargo nao ve: nem pessoa de outro tipo, nem (abaixo) a funcao de quem e usuario.
        long fornecedor = api.criar("/api/empresas/" + admin.empresaId() + "/pessoas",
                Api.pessoaJson("FORNECEDOR", GeradorDeDocumentos.cpf(), null, null));
        novoUsuario(dele, fornecedor, atendente).andExpect(status().isNotFound());

        novoUsuario(dele, pessoa, perfil("OPERADOR")).andExpect(status().isForbidden());
        novoUsuario(dele, pessoa, perfil("SOCIO")).andExpect(status().isForbidden());
        novoUsuario(dele, pessoa, atendente).andExpect(status().isAccepted());
        api.get("/api/usuarios").andExpect(jsonPath("$[*].cargo").value(hasItem("Vendedora"))).andExpect(jsonPath("$[0].ocultos").isEmpty());
        dele.get("/api/usuarios").andExpect(jsonPath("$[*].cargo").value(everyItem(nullValue()))).andExpect(jsonPath("$[0].ocultos[0]").value("cargo"));
        dele.post("/api/usuarios/" + joao.usuarioId() + "/convite").andExpect(status().isAccepted());
        dele.post("/api/usuarios/" + joao.usuarioId() + "/desativar").andExpect(status().isNoContent());
        dele.post("/api/usuarios/" + joao.usuarioId() + "/reativar").andExpect(status().isNoContent());

        for (UsuarioDeTeste.Criado intocavel : List.of(admin, socio)) {
            dele.post("/api/usuarios/" + intocavel.usuarioId() + "/desativar").andExpect(status().isForbidden());
            dele.post("/api/usuarios/" + intocavel.usuarioId() + "/convite").andExpect(status().isForbidden());
        }
        dele.post("/api/usuarios/" + usuarios.novo().usuarioId() + "/desativar").andExpect(status().isNotFound());

        // Convite feito pelo administrador para um cargo maior: ele nao cancela.
        UsuarioDeTeste.Criado contador = usuarios.novo();
        convidar(api, contador, perfil("OPERADOR")).andExpect(status().isAccepted());
        dele.post("/api/usuarios/convites-de-vinculo/" + conviteDe(contador) + "/cancelar").andExpect(status().isForbidden());

        // Cuidar dos usuarios nao cria nem troca cargo.
        dele.post("/api/perfis", "{\"nome\":\"novo\",\"permissoes\":[]}").andExpect(status().isForbidden());
        trocar(dele, joao, atendente).andExpect(status().isForbidden());
    }

    @Test
    void conviteDeQuemPerdeuALiberacaoNaoValeMais() throws Exception {
        UsuarioDeTeste.Criado socio = socio(USUARIOS);
        UsuarioDeTeste.Criado contador = usuarios.novo();
        convidar(usuarios.api(mvc, socio), contador, atendente).andExpect(status().isAccepted());
        permissoes(api, perfil("SOCIO"), BASE).andExpect(status().isNoContent());

        String convite = "/api/auth/convites-de-vinculo/" + conviteDe(contador) + "/aceitar";
        usuarios.api(mvc, contador).post(convite).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("quem convidou")));
        permissoes(api, perfil("SOCIO"), BASE + "," + USUARIOS).andExpect(status().isNoContent());
        usuarios.api(mvc, contador).post(convite).andExpect(status().isNoContent());
    }

    @Test
    void quemRecebeALiberacaoPrecisaDo2faComoOAdministrador() throws Exception {
        UsuarioDeTeste.Criado socio = socio(CARGOS);
        assertThat(autorizacao.vinculosAtivos(socio.usuarioId())).singleElement()
                .satisfies(v -> assertThat(v.administrador()).isFalse()).satisfies(v -> assertThat(v.cuidaDeAcessos()).isTrue());
        assertThat(autorizacao.vinculosAtivos(joao.usuarioId())).singleElement().satisfies(v -> assertThat(v.cuidaDeAcessos()).isFalse());
        usuarios.api(mvc, socio).get("/api/auth/eu").andExpect(jsonPath("$.conta.precisaDe2fa").value(true));
        usuarios.api(mvc, joao).get("/api/auth/eu").andExpect(jsonPath("$.conta.precisaDe2fa").value(false));
    }

    /** Se um dia a API errar a conferencia, o banco recusa do mesmo jeito: aqui, sem passar por ela. */
    @Test
    void oBancoRecusaMesmoSeAApiNaoConferir() throws Exception {
        UsuarioDeTeste.Criado socio = socio(CARGOS, USUARIOS);
        UsuarioDeTeste.Criado deFora = usuarios.novo();
        String cargoDe = "UPDATE " + schemas.login("USUARIO_EMPRESA") + " SET PERFIL_ID = ?, ATUALIZADO_POR = ? WHERE USUARIO_ID = ? AND EMPRESA_ID = ?";
        String eu = "USUARIO:" + socio.usuarioId();
        long empresa = admin.empresaId();

        assertThat(recusa(() -> jdbc.update(cargoDe, perfil("ADMINISTRADOR"), eu, socio.usuarioId(), empresa))).isEqualTo(20118);
        assertThat(recusa(() -> jdbc.update(cargoDe, atendente, eu, socio.usuarioId(), empresa))).isEqualTo(20118);
        assertThat(recusa(() -> jdbc.update(cargoDe, atendente, eu, admin.usuarioId(), empresa))).isIn(20103, 20118);  // duas travas recusam: a que responder primeiro
        assertThat(recusa(() -> jdbc.update(cargoDe, perfil("OPERADOR"), eu, joao.usuarioId(), empresa))).isEqualTo(20118);
        assertThat(recusa(() -> autorizacao.criarPerfil(empresa, "CHEFE", null, List.of("PERFIL_GERENCIAR"), eu))).isEqualTo(20108);
        assertThat(recusa(() -> autorizacao.criarPerfil(empresa, "CURIOSO", null, List.of("PESSOA_DOCUMENTO_LER"), eu))).isEqualTo(20118);
        assertThat(recusa(() -> jdbc.update("UPDATE " + schemas.login("PERFIL_PERMISSAO") + " SET ATIVO = FALSE, ATUALIZADO_POR = ? WHERE PERFIL_ID = ?"
                + " AND PERMISSAO_ID = (SELECT ID FROM " + schemas.login("PERMISSAO") + " WHERE CODIGO = 'USUARIO_GERENCIAR')", eu, perfil("SOCIO"))))
                .isEqualTo(20108);
        // Quem nao e da empresa nao se poe nela, nem mexe nos cargos; quem nao tem liberacao, tambem nao.
        String fora = "USUARIO:" + deFora.usuarioId();
        assertThat(recusa(() -> autorizacao.vincular(deFora.usuarioId(), empresa, perfil("ADMINISTRADOR"), fora))).isEqualTo(20117);
        assertThat(recusa(() -> autorizacao.criarPerfil(empresa, "INVASOR", null, List.of(), fora))).isEqualTo(20117);
        assertThat(recusa(() -> autorizacao.criarPerfil(empresa, "DOJOAO", null, List.of(), "USUARIO:" + joao.usuarioId()))).isEqualTo(20117);
        // E o que esta ao alcance passa.
        assertThat(jdbc.update(cargoDe, criarCargo(api, "BALCAO", "\"PESSOA_LER\""), eu, joao.usuarioId(), empresa)).isOne();
    }

    // ---- apoio ---------------------------------------------------------------------------------

    private UsuarioDeTeste.Criado socio(String... liberacoes) throws Exception {
        criarCargo(api, "SOCIO", BASE + "," + String.join(",", liberacoes));
        return usuarios.naEmpresa(admin.empresaId(), "SOCIO");
    }

    private long criarCargo(Api quem, String nome, String permissoes) throws Exception {
        quem.post("/api/perfis", "{\"nome\":\"" + nome + "\",\"permissoes\":[" + permissoes + "]}").andExpect(status().isCreated());
        return perfil(nome);
    }

    private static org.springframework.test.web.servlet.ResultActions permissoes(Api quem, long perfilId, String permissoes) throws Exception {
        return quem.put("/api/perfis/" + perfilId + "/permissoes", "{\"permissoes\":[" + permissoes + "]}");
    }

    private static org.springframework.test.web.servlet.ResultActions trocar(Api quem, UsuarioDeTeste.Criado de, long perfilId) throws Exception {
        return quem.put("/api/usuarios/" + de.usuarioId() + "/perfil", "{\"perfilId\":" + perfilId + "}");
    }

    private static org.springframework.test.web.servlet.ResultActions novoUsuario(Api quem, long pessoaId, long perfilId) throws Exception {
        return quem.post("/api/usuarios", "{\"pessoaId\":" + pessoaId + ",\"email\":\"n" + System.nanoTime() + "@teste.kawashi.invalid\",\"perfilId\":"
                + perfilId + "}");
    }

    private static org.springframework.test.web.servlet.ResultActions convidar(Api quem, UsuarioDeTeste.Criado convidado, long perfilId) throws Exception {
        return quem.post("/api/usuarios/convites-de-vinculo", "{\"email\":\"" + convidado.email() + "\",\"perfilId\":" + perfilId + "}");
    }

    private long conviteDe(UsuarioDeTeste.Criado convidado) {
        return jdbc.queryForObject("SELECT ID FROM " + schemas.login("CONVITE_VINCULO") + " WHERE USUARIO_ID = ? AND EMPRESA_ID = ?"
                + " AND SITUACAO = 'PENDENTE'", Long.class, convidado.usuarioId(), admin.empresaId());
    }

    private long perfil(String nome) {
        return autorizacao.perfilPorNome(admin.empresaId(), nome).orElseThrow();
    }

    /** O codigo ORA com que o banco recusou (0 se passou ou se o erro foi outro). */
    private static int recusa(ThrowingCallable acao) {
        return RegraDoBanco.codigo(org.assertj.core.api.Assertions.catchThrowable(acao));
    }
}
