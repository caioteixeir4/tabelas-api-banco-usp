package br.com.kawashi.banco.documentacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import br.com.kawashi.banco.documentacao.ModeloDoDiagrama.Campo;
import br.com.kawashi.banco.documentacao.ModeloDoDiagrama.Tabela;
import tools.jackson.databind.JsonNode;

/**
 * Os desenhos em Markdown contam a mesma historia que o modelo das tabelas? Nao precisa de banco: roda
 * tambem no GitHub. O passo a passo para mudar um diagrama esta em docs/como-atualizar-diagramas.md.
 */
class DiagramasTest {

    private static final List<Path> DOCUMENTOS = List.of(Path.of("README.md"), Path.of("docs", "diagramas.md"),
            Path.of("docs", "api-e-regras.md"), Path.of("docs", "modelo-de-dados.md"));
    /** Os desenhos dos outros dois repositorios: conferidos quando eles estao ao lado (no GitHub, nao estao). */
    private static final List<Path> VIZINHOS = List.of(Path.of("..", "bff-banco-usp", "README.md"),
            Path.of("..", "regras-banco-usp", "README.md"),
            Path.of("..", "regras-banco-usp", "infra", "docs", "arquitetura.md"));
    private static final Path MODELO_ESCRITO = Path.of("docs", "modelo-de-dados.md");
    private static final Path GUIA = Path.of("docs", "como-atualizar-diagramas.md");

    private static final Pattern BLOCO = Pattern.compile("^```mermaid\\n(.*?)^```", Pattern.DOTALL | Pattern.MULTILINE);
    private static final Pattern RELACAO = Pattern.compile(
            "^\\s*(\\w+) (\\|\\||\\|o|o\\||\\}o|\\}\\|)--(\\|\\||o\\||\\|o|o\\{|\\|\\{) (\\w+) : .*$");
    private static final Pattern ENTIDADE = Pattern.compile("^\\s*(\\w+) \\{$");
    private static final Pattern CAMPO = Pattern.compile("^\\s*(number|varchar|boolean|timestamp|clob|blob) (\\w+)( (?:PK|FK|UK))?( \".*\")?$");

    private final ModeloDoDiagrama modelo = ModeloDoDiagrama.ler();

    @Test
    void camposDosDesenhosExistemNoModeloComOMesmoTipoEAMesmaChave() {
        List<String> erros = new ArrayList<>();
        int conferidos = 0;
        for (Desenho d : desenhos("erDiagram")) {
            Tabela tabela = null;
            for (String linha : d.texto().split("\n")) {
                Matcher entidade = ENTIDADE.matcher(linha);
                Matcher campo = CAMPO.matcher(linha);
                if (entidade.matches()) {
                    tabela = modelo.tabelas.get(entidade.group(1));
                    if (tabela == null) {
                        erros.add(d.onde() + ": a tabela " + entidade.group(1) + " nao existe no modelo");
                    }
                } else if (campo.matches() && tabela != null) {
                    conferidos++;
                    Campo c = tabela.campos().get(campo.group(2));
                    String nome = tabela.nome() + "." + campo.group(2);
                    if (c == null) {
                        erros.add(d.onde() + ": o campo " + nome + " nao existe no modelo");
                        continue;
                    }
                    if (!c.tipo().toLowerCase().startsWith(campo.group(1))) {
                        erros.add(d.onde() + ": " + nome + " esta como " + campo.group(1) + ", e o modelo diz " + c.tipo());
                    }
                    String chave = campo.group(3) == null ? "" : campo.group(3).trim();
                    String esperada = c.pk() ? "PK" : c.fkTabela() != null ? "FK" : c.unico() ? "UK" : "";
                    if (!chave.equals(esperada)) {
                        erros.add(d.onde() + ": " + nome + " esta com a chave '" + chave + "', e o modelo diz '" + esperada + "'");
                    }
                }
            }
        }
        assertThat(erros).as("Diagramas diferentes de %s (ver %s)", ModeloDoDiagrama.ARQUIVO, GUIA).isEmpty();
        assertThat(conferidos).as("campos conferidos").isPositive();
    }

    @Test
    void ligacoesDosDesenhosSaoChavesEstrangeirasDeVerdade() {
        List<String> erros = new ArrayList<>();
        int conferidas = 0;
        for (Desenho d : desenhos("erDiagram")) {
            for (String linha : d.texto().split("\n")) {
                if (!linha.contains("--")) {
                    continue;
                }
                Matcher r = RELACAO.matcher(linha);
                if (!r.matches()) {
                    erros.add(d.onde() + ": ligacao que o teste nao entende: " + linha.trim());
                    continue;
                }
                conferidas++;
                // Convencao dos nossos desenhos: o pai fica sempre a esquerda.
                Tabela filho = modelo.tabelas.get(r.group(4));
                List<Campo> fks = filho == null ? List.of()
                        : filho.campos().values().stream().filter(c -> r.group(1).equals(c.fkTabela())).toList();
                if (fks.isEmpty()) {
                    erros.add(d.onde() + ": " + r.group(4) + " nao tem chave estrangeira para " + r.group(1));
                    continue;
                }
                boolean paiOpcional = r.group(2).contains("o");
                boolean umSo = !r.group(3).contains("{");
                if (fks.stream().noneMatch(c -> c.nulo() == paiOpcional && (c.unico() || c.pk()) == umSo)) {
                    erros.add(d.onde() + ": a quantidade da ligacao " + r.group(1) + " -> " + r.group(4)
                            + " nao bate com a chave (opcional e/ou unica): " + fks);
                }
            }
        }
        assertThat(erros).as("Ligacoes diferentes de %s (ver %s)", ModeloDoDiagrama.ARQUIVO, GUIA).isEmpty();
        assertThat(conferidas).as("ligacoes conferidas").isPositive();
    }

    @Test
    void todaChaveEstrangeiraDoModeloTemALinhaDesenhadaEViceVersa() {
        List<String> erros = new ArrayList<>();
        for (JsonNode quadro : modelo.json.get("diagramas")) {
            Map<String, JsonNode> porId = new LinkedHashMap<>();
            quadro.get("tabelas").forEach(t -> porId.put(t.get("id").asString(), t));
            TreeSet<String> chaves = new TreeSet<>();
            porId.forEach((id, t) -> t.get("campos").forEach(c -> {
                if (c.has("fk") && !t.path("fantasma").asBoolean(false)) {
                    chaves.add(c.get("fk").get("t").asString() + "." + c.get("fk").get("c").asString() + " -> " + id + "."
                            + c.get("n").asString());
                }
            }));
            TreeSet<String> linhas = new TreeSet<>();
            quadro.get("relacoes").forEach(r -> {
                if (!porId.containsKey(r.get("pai").asString()) || !porId.containsKey(r.get("filho").asString())) {
                    erros.add(quadro.get("id").asString() + ": ligacao com tabela que nao esta no quadro: " + r);
                    return;
                }
                if (!porId.get(r.get("filho").asString()).path("fantasma").asBoolean(false)) {
                    for (String fk : r.get("fk").asString().replaceAll("[()]", "").split(",\\s*")) {
                        linhas.add(r.get("pai").asString() + " -> " + r.get("filho").asString() + "." + fk);
                    }
                }
            });
            for (String chave : chaves) {
                if (!linhas.contains(chave.replaceFirst("\\.\\w+ ->", " ->"))) {
                    erros.add(quadro.get("id").asString() + ": falta em \"relacoes\" a chave " + chave);
                }
            }
        }
        assertThat(erros).as("Campos e linhas de %s (ver %s)", ModeloDoDiagrama.ARQUIVO, GUIA).isEmpty();
    }

    @Test
    void todaTabelaEstaNaVisaoGeralDoModeloDeDados() {
        String texto = ModeloDoDiagrama.texto(MODELO_ESCRITO);
        Map<String, String> linhaDoSchema = Map.of("padrao", "| `KAWASHI_ENV_<AMB>` |", "login",
                "| `KAWASHI_ENV_<AMB>_LOGIN` |", "sessao", "| `KAWASHI_ENV_<AMB>_SESSAO` |", "log",
                "| `KAWASHI_ENV_<AMB>_LOG` |");
        List<String> erros = new ArrayList<>();
        int total = 0;
        for (Tabela t : modelo.tabelas.values()) {
            // As do SYS sao do repositorio de regras; a LOG_CADEIA e o controle interno do log.
            if (t.visao() || t.schema().equals("adm") || t.nome().equals("LOG_CADEIA")) {
                continue;
            }
            total++;
            String inicio = linhaDoSchema.get(t.schema());
            boolean esta = texto.lines().anyMatch(l -> l.startsWith(inicio) && l.contains("`" + t.nome() + "`"));
            if (!esta) {
                erros.add(t.nome() + " falta na linha " + inicio + " de \"Visao geral\"");
            }
        }
        if (!texto.contains("São " + total + " tabelas de negócio")) {
            erros.add("a contagem de tabelas da \"Visao geral\" deveria ser " + total);
        }
        assertThat(erros).as("%s (ver %s)", MODELO_ESCRITO, GUIA).isEmpty();
    }

    @Test
    void todoDesenhoUsaACorPadrao() {
        String guia = ModeloDoDiagrama.texto(GUIA);
        Matcher padrao = Pattern.compile("^%%\\{init: .*\\}%%$", Pattern.MULTILINE).matcher(guia);
        assertThat(padrao.find()).as("a linha de cores padrao esta em %s", GUIA).isTrue();
        Map<String, String> cores = classes(guia);
        assertThat(cores).as("a tabela de cores esta em %s", GUIA).isNotEmpty();
        List<String> erros = new ArrayList<>();
        List<Path> todos = new ArrayList<>(DOCUMENTOS);
        VIZINHOS.stream().filter(Files::exists).forEach(todos::add);
        for (Desenho d : desenhos("", todos)) {
            if (!d.texto().startsWith(padrao.group() + "\n")) {
                erros.add(d.onde() + ": nao comeca com a linha de cores padrao");
            }
            Map<String, String> definidas = classes(d.texto());
            definidas.forEach((nome, cor) -> {
                if (!cor.equals(cores.get(nome))) {
                    erros.add(d.onde() + ": a cor \"" + nome + "\" nao e a da tabela do guia");
                }
            });
            // Classe usada e nao definida nao da erro nenhum no Mermaid: a caixa so sai sem cor.
            TreeSet<String> usadas = new TreeSet<>();
            Matcher u = Pattern.compile("[\\])}\\w]:::(\\w+)|^\\s*class [\\w,]+ (\\w+)$", Pattern.MULTILINE).matcher(d.texto());
            while (u.find()) {
                usadas.add(u.group(1) != null ? u.group(1) : u.group(2));
            }
            usadas.removeAll(definidas.keySet());
            if (!usadas.isEmpty()) {
                erros.add(d.onde() + ": cor usada sem classDef: " + usadas);
            }
            // Cor avulsa quebra o padrao: caixa so com classe; fundo, so os do guia.
            d.texto().lines().map(String::trim).filter(l -> l.matches("(style|linkStyle) .*")
                    || l.matches("(rect|box) .*") && !guia.contains("`" + l.replaceFirst("^box ", "") + "`"))
                    .forEach(l -> erros.add(d.onde() + ": cor fora do padrao: " + l));
        }
        assertThat(erros).as("Cores (ver %s)", GUIA).isEmpty();
    }

    /** nome -> cores de cada classDef, no guia ou num desenho. */
    private static Map<String, String> classes(String texto) {
        Map<String, String> classes = new LinkedHashMap<>();
        Matcher m = Pattern.compile("classDef (\\w+) (\\S+?)`?(?:\\s|$)").matcher(texto);
        while (m.find()) {
            classes.put(m.group(1), m.group(2));
        }
        return classes;
    }

    private record Desenho(Path arquivo, int linha, String texto) {
        String onde() {
            return arquivo + ":" + linha;
        }
    }

    /** Os blocos mermaid dos documentos que tem uma linha igual ao tipo pedido (vazio: todos). */
    private static List<Desenho> desenhos(String tipo) {
        return desenhos(tipo, DOCUMENTOS);
    }

    private static List<Desenho> desenhos(String tipo, List<Path> documentos) {
        List<Desenho> lista = new ArrayList<>();
        for (Path arquivo : documentos) {
            String texto = ModeloDoDiagrama.texto(arquivo);
            Matcher m = BLOCO.matcher(texto);
            while (m.find()) {
                if (tipo.isEmpty() || m.group(1).lines().anyMatch(tipo::equals)) {
                    lista.add(new Desenho(arquivo, (int) texto.substring(0, m.start()).lines().count() + 1, m.group(1)));
                }
            }
        }
        return lista;
    }
}
