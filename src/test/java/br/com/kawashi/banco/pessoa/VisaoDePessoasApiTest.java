package br.com.kawashi.banco.pessoa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import br.com.kawashi.banco.autorizacao.Autorizacao;
import br.com.kawashi.banco.testes.Api;
import br.com.kawashi.banco.testes.GeradorDeDocumentos;
import br.com.kawashi.banco.testes.IntegracaoApi;
import br.com.kawashi.banco.testes.UsuarioDeTeste;

/**
 * O administrador da empresa (o Carlos) escolhe, por cargo, o que o empregado (o Joao) ve das pessoas:
 * de quais tipos, e quais dados. O que o cargo nao ve nao sai da API por caminho nenhum.
 */
@IntegracaoApi
class VisaoDePessoasApiTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioDeTeste usuarios;
    @Autowired
    private Autorizacao autorizacao;

    private UsuarioDeTeste.Criado carlos;
    private Api admin;
    private String cpf;
    private long cliente;
    private int cargos;

    @BeforeEach
    void preparar() throws Exception {
        carlos = usuarios.novo();
        admin = usuarios.api(mvc, carlos);
        cpf = GeradorDeDocumentos.cpf();
        cliente = admin.criar(pessoas(), Api.pessoaJson("CLIENTE", cpf, null, null));
    }

    private String pessoas() {
        return "/api/empresas/" + carlos.empresaId() + "/pessoas";
    }

    /** Um empregado novo, num cargo novo so com estas permissoes. */
    private Api comCargo(String... permissoes) {
        String cargo = "CARGO_" + (++cargos);
        autorizacao.criarPerfil(carlos.empresaId(), cargo, null, List.of(permissoes), UsuarioDeTeste.QUEM);
        return usuarios.api(mvc, usuarios.naEmpresa(carlos.empresaId(), cargo));
    }

    @Test
    void empregadoVeSoONomeDosClientes() throws Exception {
        long contato = admin.criar("/api/pessoas/" + cliente + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"ana@exemplo.com.br\"}");
        long endereco = admin.criar("/api/pessoas/" + cliente + "/enderecos",
                "{\"logradouro\":\"Rua Sigilosa\",\"cidade\":\"Sao Paulo\",\"uf\":\"SP\",\"cep\":\"01001000\"}");
        long socio = admin.socio(carlos.empresaId(), "60.5");

        Api joao = comCargo("PESSOA_LER", "TIPO_CLIENTE");
        joao.get("/api/pessoas/" + cliente).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Fulano de Tal"))
                .andExpect(jsonPath("$.documento").isEmpty())
                .andExpect(jsonPath("$.ocultos", contains("documento", "participacao", "cargo")))
                .andExpect(content().string(not(containsString(cpf.substring(3, 6) + "." + cpf.substring(6, 9)))));
        // A lista e o total so contam os clientes (ha tambem o socio e o cadastro dos usuarios).
        joao.get(pessoas()).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.itens[0].id").value(cliente)).andExpect(jsonPath("$.itens[0].documento").isEmpty());
        joao.get(pessoas() + "?tipo=SOCIO").andExpect(status().isOk()).andExpect(jsonPath("$.itens", empty()));
        // Nenhum outro caminho entrega o que a tela esconde.
        joao.get("/api/pessoas/" + socio).andExpect(status().isNotFound());
        for (String caminho : List.of("/api/pessoas/" + cliente + "/documento", "/api/pessoas/" + cliente + "/contatos",
                "/api/pessoas/" + cliente + "/enderecos", "/api/contatos/" + contato, "/api/contatos/" + contato + "/valor",
                "/api/enderecos/" + endereco)) {
            joao.get(caminho).andExpect(status().isForbidden());
        }
    }

    @Test
    void cadaPermissaoAbreSoOSeuDado() throws Exception {
        long contato = admin.criar("/api/pessoas/" + cliente + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"ana@exemplo.com.br\"}");
        admin.criar("/api/pessoas/" + cliente + "/enderecos",
                "{\"logradouro\":\"Rua A\",\"cidade\":\"Sao Paulo\",\"uf\":\"SP\",\"cep\":\"01001000\"}");
        long socio = admin.socio(carlos.empresaId(), "60.5");

        Api documento = comCargo("PESSOA_LER", "TIPO_CLIENTE", "PESSOA_DOCUMENTO_LER");
        documento.get("/api/pessoas/" + cliente).andExpect(jsonPath("$.documento").value(containsString("***")))
                .andExpect(jsonPath("$.ocultos", contains("participacao", "cargo")));
        documento.get("/api/pessoas/" + cliente + "/documento").andExpect(status().isForbidden());
        documento.get("/api/pessoas/" + cliente + "/contatos").andExpect(status().isForbidden());

        Api contatos = comCargo("PESSOA_LER", "TIPO_CLIENTE", "PESSOA_CONTATO_LER");
        contatos.get("/api/pessoas/" + cliente + "/contatos").andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].valor").value("a***@exemplo.com.br"));
        contatos.get("/api/pessoas/" + cliente + "/enderecos").andExpect(status().isForbidden());
        contatos.get("/api/contatos/" + contato + "/valor").andExpect(status().isForbidden());

        comCargo("PESSOA_LER", "TIPO_CLIENTE", "PESSOA_ENDERECO_LER").get("/api/pessoas/" + cliente + "/enderecos").andExpect(status().isOk());
        comCargo("PESSOA_LER", "TIPO_SOCIO", "PESSOA_FUNCAO_LER").get("/api/pessoas/" + socio)
                .andExpect(jsonPath("$.participacao").value(60.5)).andExpect(jsonPath("$.ocultos", contains("documento")));
    }

    @Test
    void revelarDocumentoNaoRevelaContatoENemOContrario() throws Exception {
        long contato = admin.criar("/api/pessoas/" + cliente + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"ana@exemplo.com.br\"}");
        String[] ver = {"PESSOA_LER", "TIPO_CLIENTE", "PESSOA_DOCUMENTO_LER", "PESSOA_CONTATO_LER"};
        Api doc = comCargo(ver[0], ver[1], ver[2], ver[3], "DOCUMENTO_REVELAR");
        doc.get("/api/pessoas/" + cliente + "/documento").andExpect(status().isOk()).andExpect(jsonPath("$.documento").value(cpf));
        doc.get("/api/contatos/" + contato + "/valor").andExpect(status().isForbidden());
        Api con = comCargo(ver[0], ver[1], ver[2], ver[3], "CONTATO_REVELAR");
        con.get("/api/contatos/" + contato + "/valor").andExpect(status().isOk()).andExpect(jsonPath("$.valor").value("ana@exemplo.com.br"));
        con.get("/api/pessoas/" + cliente + "/documento").andExpect(status().isForbidden());
        // Revelar sem ver: nada.
        Api soRevelar = comCargo("PESSOA_LER", "TIPO_CLIENTE", "DOCUMENTO_REVELAR", "CONTATO_REVELAR");
        soRevelar.get("/api/pessoas/" + cliente + "/documento").andExpect(status().isForbidden());
        soRevelar.get("/api/contatos/" + contato + "/valor").andExpect(status().isForbidden());
    }

    @Test
    void verPessoasSemNenhumTipoNaoMostraNinguem() throws Exception {
        Api ninguem = comCargo("PESSOA_LER", "PESSOA_DOCUMENTO_LER");
        ninguem.get(pessoas()).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        ninguem.get("/api/pessoas/" + cliente).andExpect(status().isNotFound());
    }

    @Test
    void dadoOcultoNaoOrdenaALista() throws Exception {
        Api joao = comCargo("PESSOA_LER", "TIPO_CLIENTE", "TIPO_SOCIO");
        // O Spring tambem aceita o nome do campo escrito de outros jeitos.
        for (String campo : List.of("participacao", "Participacao", "_participacao", "cargo", "documento", "documentoIndice")) {
            joao.get(pessoas() + "?sort=" + campo).andExpect(status().isBadRequest());
        }
        joao.get(pessoas() + "?sort=nome,desc").andExpect(status().isOk());
        admin.get(pessoas() + "?sort=participacao").andExpect(status().isOk());
    }

    @Test
    void quemGerenciaNaoMexeNoQueNaoVe() throws Exception {
        long colaborador = admin.criar(pessoas(), Api.pessoaJson("COLABORADOR", GeradorDeDocumentos.cpf(), null, "Gerente"));
        Api joao = comCargo("PESSOA_LER", "PESSOA_GERENCIAR", "TIPO_CLIENTE", "TIPO_COLABORADOR");
        // Muda o nome sem mandar o que nao ve: o cargo e o documento ficam como estavam.
        joao.put("/api/pessoas/" + colaborador, "{\"tipo\":\"COLABORADOR\",\"natureza\":\"F\",\"nome\":\"Nome Novo\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Nome Novo")).andExpect(jsonPath("$.cargo").isEmpty());
        admin.get("/api/pessoas/" + colaborador).andExpect(jsonPath("$.nome").value("Nome Novo")).andExpect(jsonPath("$.cargo").value("Gerente"));
        // Mandar o documento (certo ou errado) nao serve para adivinhar: a resposta e a mesma.
        for (String tentativa : List.of(cpf, GeradorDeDocumentos.cpf())) {
            joao.put("/api/pessoas/" + cliente, Api.pessoaJson("CLIENTE", tentativa, null, null)).andExpect(status().isForbidden());
        }
        joao.put("/api/pessoas/" + colaborador, "{\"tipo\":\"COLABORADOR\",\"natureza\":\"F\",\"nome\":\"X\",\"cargo\":\"Diretor\"}")
                .andExpect(status().isForbidden());
        joao.post("/api/pessoas/" + cliente + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"x@exemplo.com.br\"}").andExpect(status().isForbidden());
        // Quem ve o documento continua obrigado a manda-lo.
        admin.put("/api/pessoas/" + cliente, "{\"tipo\":\"CLIENTE\",\"natureza\":\"F\",\"nome\":\"X\"}").andExpect(status().isBadRequest());
    }

    @Test
    void cadastraSoOsTiposQueAlcancaESocioSoVendoAParticipacao() throws Exception {
        long socio = admin.socio(carlos.empresaId(), "60");
        Api joao = comCargo("PESSOA_LER", "PESSOA_GERENCIAR", "TIPO_CLIENTE", "TIPO_SOCIO");
        joao.post(pessoas(), Api.pessoaJson("CLIENTE", GeradorDeDocumentos.cpf(), null, null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.documento").isEmpty());
        joao.post(pessoas(), Api.pessoaJson("FORNECEDOR", GeradorDeDocumentos.cpf(), null, null)).andExpect(status().isForbidden());
        // A regra dos 100% responderia "ainda estao disponiveis 40%": conta a participacao dos outros.
        joao.post(pessoas(), Api.pessoaJson("SOCIO", GeradorDeDocumentos.cpf(), "50", null)).andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("dispon"))));
        // Tipo fora do alcance: nem alterar, nem excluir (404, como se nao existisse).
        Api soCliente = comCargo("PESSOA_GERENCIAR", "TIPO_CLIENTE");
        soCliente.delete("/api/pessoas/" + socio).andExpect(status().isNotFound());
        soCliente.post("/api/pessoas/" + socio + "/inativar").andExpect(status().isNotFound());
        soCliente.post("/api/pessoas/" + socio + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"x@exemplo.com.br\"}").andExpect(status().isNotFound());
    }

    @Test
    void mudarOCargoValeNaHora() throws Exception {
        Api joao = comCargo("PESSOA_LER", "TIPO_CLIENTE");
        joao.get("/api/pessoas/" + cliente).andExpect(jsonPath("$.documento").isEmpty());
        long cargo = autorizacao.perfilPorNome(carlos.empresaId(), "CARGO_1").orElseThrow();
        admin.put("/api/perfis/" + cargo + "/permissoes", "{\"permissoes\":[\"PESSOA_LER\",\"TIPO_CLIENTE\",\"PESSOA_DOCUMENTO_LER\"]}")
                .andExpect(status().isNoContent());
        joao.get("/api/pessoas/" + cliente).andExpect(jsonPath("$.documento").isNotEmpty());
        admin.put("/api/perfis/" + cargo + "/permissoes", "{\"permissoes\":[\"PESSOA_LER\",\"TIPO_CLIENTE\"]}").andExpect(status().isNoContent());
        joao.get("/api/pessoas/" + cliente).andExpect(jsonPath("$.documento").isEmpty());
    }

    /** Cada empresa e dona dos seus cargos: o mesmo nome, com regras diferentes, e uma nao alcanca o cargo da outra. */
    @Test
    void cadaEmpresaCriaOsSeusCargosComAsSuasLiberacoes() throws Exception {
        UsuarioDeTeste.Criado bia = usuarios.novo();
        Api adminB = usuarios.api(mvc, bia);
        String pessoasB = "/api/empresas/" + bia.empresaId() + "/pessoas";
        long clienteB = adminB.criar(pessoasB, Api.pessoaJson("CLIENTE", GeradorDeDocumentos.cpf(), null, null));

        admin.post("/api/perfis", "{\"nome\":\"Atendente\",\"permissoes\":[\"PESSOA_LER\",\"TIPO_CLIENTE\",\"PESSOA_DOCUMENTO_LER\"]}")
                .andExpect(status().isCreated());
        adminB.post("/api/perfis", "{\"nome\":\"Atendente\",\"permissoes\":[\"PESSOA_LER\",\"TIPO_CLIENTE\"]}")
                .andExpect(status().isCreated());
        Api naA = usuarios.api(mvc, usuarios.naEmpresa(carlos.empresaId(), "ATENDENTE"));
        Api naB = usuarios.api(mvc, usuarios.naEmpresa(bia.empresaId(), "ATENDENTE"));

        naA.get("/api/pessoas/" + cliente).andExpect(status().isOk()).andExpect(jsonPath("$.documento").value(containsString("***")));
        naB.get("/api/pessoas/" + clienteB).andExpect(status().isOk()).andExpect(jsonPath("$.documento").isEmpty());
        naB.get("/api/pessoas/" + cliente).andExpect(status().isNotFound());

        // A empresa B nao edita o cargo da A, e mudar o dela nao muda o da A.
        long cargoA = autorizacao.perfilPorNome(carlos.empresaId(), "ATENDENTE").orElseThrow();
        long cargoB = autorizacao.perfilPorNome(bia.empresaId(), "ATENDENTE").orElseThrow();
        adminB.put("/api/perfis/" + cargoA + "/permissoes", "{\"permissoes\":[]}").andExpect(status().isNotFound());
        adminB.put("/api/perfis/" + cargoB + "/permissoes", "{\"permissoes\":[]}").andExpect(status().isNoContent());
        naB.get("/api/pessoas/" + clienteB).andExpect(status().isForbidden());
        naA.get("/api/pessoas/" + cliente).andExpect(status().isOk()).andExpect(jsonPath("$.documento").isNotEmpty());
    }

    @Test
    void osContatosDasFiliaisContinuamVindoComAFilial() throws Exception {
        long filial = admin.filial();
        admin.criar("/api/filiais/" + filial + "/contatos", "{\"tipo\":\"EMAIL\",\"valor\":\"loja@exemplo.com.br\"}");
        comCargo("FILIAL_LER").get("/api/filiais/" + filial + "/contatos").andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    }

    /** Campo novo na resposta: decida se todo cargo pode ver ou se precisa de permissao propria, e ponha numa das listas. */
    @Test
    void todoCampoDaRespostaFoiClassificado() {
        List<String> livres = List.of("id", "empresaId", "tipo", "natureza", "nome", "ativa", "criadoEm", "atualizadoEm", "ocultos");
        List<String> comPermissao = List.of("documento", "participacao", "cargo");
        assertThat(Arrays.stream(PessoaResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .as("campos de PessoaResponse sem decisao de quem pode ver (ver VisaoDePessoas)")
                .containsExactlyInAnyOrderElementsOf(java.util.stream.Stream.concat(livres.stream(), comPermissao.stream()).toList());
    }
}
