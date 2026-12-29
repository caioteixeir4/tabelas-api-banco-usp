package br.com.kawashi.banco.documentacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import br.com.kawashi.banco.documentacao.ModeloDoDiagrama.Campo;
import br.com.kawashi.banco.documentacao.ModeloDoDiagrama.Tabela;
import br.com.kawashi.banco.testes.IntegracaoApi;
import tools.jackson.databind.JsonNode;

/**
 * O modelo desenhado (docs/diagrama-tabelas.html) e igual ao Oracle? Compara tabela por tabela e campo
 * por campo: nome, tipo, se aceita nulo, chave primaria, estrangeira e valor unico. Quando falta um
 * campo, a mensagem ja traz a linha do JSON pronta para colar. Passo a passo em
 * docs/como-atualizar-diagramas.md.
 */
@IntegracaoApi
class DiagramasBancoTest {

    private static final Map<String, String> SUFIXO = Map.of("padrao", "", "login", "_LOGIN", "sessao", "_SESSAO", "log", "_LOG");
    /** Existem no banco e ficam fora do desenho de proposito. */
    private static final Set<String> FORA_DO_DESENHO = Set.of("flyway_schema_history");
    /** Controle interno do log: a conta da API nao a enxerga, entao daqui nao da para conferir. */
    private static final Set<String> INVISIVEL_PARA_A_API = Set.of("LOG_CADEIA");

    @Autowired
    private JdbcTemplate jdbc;

    private final ModeloDoDiagrama modelo = ModeloDoDiagrama.ler();

    @Test
    void oDesenhoDasTabelasEIgualAoBanco() {
        String ambiente = jdbc.queryForObject("SELECT SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') FROM DUAL", String.class);
        List<String> erros = new ArrayList<>();
        SUFIXO.forEach((schema, sufixo) -> comparar(schema, ambiente + sufixo, ambiente, erros));
        assertThat(erros).as("%s diferente do banco (ver docs/como-atualizar-diagramas.md)", ModeloDoDiagrama.ARQUIVO).isEmpty();
    }

    /** Cada chave, CHECK e indice desenhado em "restricoes" existe com esse nome, e nenhum do banco ficou de fora. */
    @Test
    void asRestricoesDesenhadasExistemNoBanco() {
        String ambiente = jdbc.queryForObject("SELECT SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') FROM DUAL", String.class);
        List<String> erros = new ArrayList<>();
        for (JsonNode quadro : modelo.json.get("diagramas")) {
            for (JsonNode t : quadro.get("tabelas")) {
                String nome = t.get("nome").asString();
                String sufixo = SUFIXO.get(t.get("schema").asString());
                if (sufixo == null || nome.startsWith("V_") || t.path("fantasma").asBoolean(false) || INVISIVEL_PARA_A_API.contains(nome)) {
                    continue;
                }
                Set<String> banco = new TreeSet<>(jdbc.queryForList("""
                        SELECT constraint_name FROM all_constraints
                         WHERE owner = ? AND table_name = ? AND generated = 'USER NAME'
                        UNION
                        SELECT index_name FROM all_indexes WHERE table_owner = ? AND table_name = ? AND generated = 'N'
                        """, String.class, ambiente + sufixo, nome, ambiente + sufixo, nome));
                Set<String> desenho = new TreeSet<>();
                t.path("restricoes").forEach(r -> desenho.add(r.get("nome").asString()));
                Set<String> faltam = new TreeSet<>(banco);
                faltam.removeAll(desenho);
                desenho.removeAll(banco);
                t.path("restricoes").forEach(r -> {
                    if (r.get("tipo").asString().equals("CHECK")) {
                        jdbc.queryForList("SELECT search_condition_vc FROM all_constraints WHERE owner = ? AND constraint_name = ?",
                                String.class, ambiente + sufixo, r.get("nome").asString()).stream()
                                .filter(regra -> !semEspacos(regra).equals(semEspacos(r.get("regra").asString())))
                                .forEach(regra -> erros.add(nome + ": a regra de " + r.get("nome").asString()
                                        + " mudou. No banco: " + regra.replaceAll("\\s+", " ")));
                    }
                });
                if (!faltam.isEmpty() || !desenho.isEmpty()) {
                    erros.add(nome + ": faltam em \"restricoes\" " + faltam + "; nao existem no banco " + desenho);
                }
            }
        }
        assertThat(erros).as("%s diferente do banco (ver docs/como-atualizar-diagramas.md)", ModeloDoDiagrama.ARQUIVO).isEmpty();
    }

    private static String semEspacos(String regra) {
        return regra.replaceAll("[\\s\"()]", "").toUpperCase();
    }

    private void comparar(String schema, String dono, String ambiente, List<String> erros) {
        Map<String, Map<String, Campo>> banco = lerDoBanco(dono, ambiente);
        assertThat(banco).as("tabelas visiveis em %s", dono).isNotEmpty();
        Set<String> tabelasDoBanco = new TreeSet<>(jdbc.queryForList("SELECT table_name FROM all_tables WHERE owner = ?",
                String.class, dono));
        tabelasDoBanco.removeAll(FORA_DO_DESENHO);
        for (String nome : tabelasDoBanco) {
            if (!modelo.tabelas.containsKey(nome)) {
                erros.add("tabela nova no banco, falta no desenho: " + dono + "." + nome);
            }
        }
        for (Tabela t : modelo.tabelas.values()) {
            if (!t.schema().equals(schema) || INVISIVEL_PARA_A_API.contains(t.nome())) {
                continue;
            }
            Map<String, Campo> reais = banco.get(t.nome());
            if (reais == null) {
                erros.add(t.nome() + " esta no desenho e nao existe em " + dono);
                continue;
            }
            for (Campo real : reais.values()) {
                Campo desenhado = t.campos().get(real.nome());
                if (desenhado == null) {
                    erros.add("campo novo em " + t.nome() + ", falta no desenho. Cole em \"campos\": " + linhaDoJson(real));
                } else if (t.visao() ? !desenhado.tipo().equals(real.tipo()) : !desenhado.equals(real)) {
                    erros.add(t.nome() + "." + real.nome() + " mudou:\n    desenho: " + desenhado + "\n    banco:   " + real);
                }
            }
            for (String nome : t.campos().keySet()) {
                if (!reais.containsKey(nome)) {
                    erros.add(t.nome() + "." + nome + " esta no desenho e nao existe mais no banco");
                }
            }
        }
    }

    private Map<String, Map<String, Campo>> lerDoBanco(String dono, String ambiente) {
        // tabela -> campo -> P (primaria), U (unico sozinho), C (unico com outros), F (estrangeira, com o alvo)
        Map<String, Map<String, String>> chaves = new LinkedHashMap<>();
        jdbc.query("""
                SELECT c.table_name, c.constraint_type, cc.column_name,
                       (SELECT COUNT(*) FROM all_cons_columns x
                         WHERE x.owner = c.owner AND x.constraint_name = c.constraint_name) AS quantos,
                       r.table_name AS alvo, rc.column_name AS campo_alvo
                  FROM all_constraints c
                  JOIN all_cons_columns cc ON cc.owner = c.owner AND cc.constraint_name = c.constraint_name
                  LEFT JOIN all_constraints r ON r.owner = c.r_owner AND r.constraint_name = c.r_constraint_name
                  LEFT JOIN all_cons_columns rc ON rc.owner = r.owner AND rc.constraint_name = r.constraint_name
                        AND rc.position = cc.position
                 WHERE c.owner = ? AND c.constraint_type IN ('P', 'U', 'R')
                """, rs -> {
            String campo = rs.getString(1) + "." + rs.getString(3);
            Map<String, String> doCampo = chaves.computeIfAbsent(campo, k -> new LinkedHashMap<>());
            switch (rs.getString(2)) {
                case "P" -> doCampo.put("P", "");
                case "U" -> doCampo.put(rs.getInt(4) == 1 ? "U" : "C", "");
                default -> {
                    // Chave composta (perfil da mesma empresa): vale a ligacao de cada campo com o seu par.
                    doCampo.merge("F", rs.getString(5) + "." + rs.getString(6), (a, b) -> a + "|" + b);
                }
            }
        }, dono);

        Map<String, Map<String, Campo>> tabelas = new LinkedHashMap<>();
        jdbc.query("""
                SELECT table_name, column_name, data_type, char_length, char_used, data_precision, data_scale, nullable
                  FROM all_tab_columns WHERE owner = ? ORDER BY table_name, column_id
                """, rs -> {
            String tabela = rs.getString(1);
            String nome = rs.getString(2);
            Map<String, String> k = chaves.getOrDefault(tabela + "." + nome, Map.of());
            Campo desenhado = modelo.tabelas.containsKey(tabela) ? modelo.tabelas.get(tabela).campos().get(nome) : null;
            String fk = escolher(k.get("F"), desenhado);
            tabelas.computeIfAbsent(tabela, t -> new LinkedHashMap<>()).put(nome, new Campo(nome,
                    tipo(rs.getString(3), rs.getInt(4), rs.getString(5), rs.getString(6), rs.getInt(7)), k.containsKey("P"),
                    "Y".equals(rs.getString(8)), k.containsKey("U"), !k.containsKey("U") && k.containsKey("C"),
                    fk == null ? null : fk.substring(0, fk.indexOf('.')), fk == null ? null : fk.substring(fk.indexOf('.') + 1)));
        }, dono);
        return tabelas;
    }

    /** Um campo pode estar em duas chaves estrangeiras: vale a desenhada, se for uma delas. */
    private static String escolher(String fks, Campo desenhado) {
        if (fks == null) {
            return null;
        }
        List<String> opcoes = List.of(fks.split("\\|"));
        String atual = desenhado == null ? null : desenhado.fkTabela() + "." + desenhado.fkCampo();
        return opcoes.contains(atual) ? atual : opcoes.get(0);
    }

    private static String tipo(String tipo, int tamanho, String unidade, String precisao, int escala) {
        if (tipo.equals("VARCHAR2")) {
            return "VARCHAR2(" + tamanho + ("C".equals(unidade) ? " CHAR)" : ")");
        }
        if (tipo.equals("NUMBER") && precisao != null) {
            return "NUMBER(" + precisao + (escala == 0 ? ")" : "," + escala + ")");
        }
        return tipo;
    }

    private static String linhaDoJson(Campo c) {
        return "{ \"n\": \"" + c.nome() + "\", \"t\": \"" + c.tipo() + "\"" + (c.pk() ? ", \"pk\": true" : "")
                + (c.unico() ? ", \"uq\": true" : "")
                + (c.unicoComOutros() ? ", \"uq\": true, \"uqCom\": [\"OS CAMPOS DA CHAVE\"]" : "") + (c.nulo() ? ", \"nulo\": true" : "")
                + (c.fkTabela() == null ? ""
                        : ", \"fk\": { \"t\": \"" + c.fkTabela() + "\", \"c\": \"" + c.fkCampo() + "\" }")
                + " }";
    }
}
