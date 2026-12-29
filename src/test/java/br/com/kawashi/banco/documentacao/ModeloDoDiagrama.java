package br.com.kawashi.banco.documentacao;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * O modelo das tabelas como esta na documentacao: o JSON dentro de docs/diagrama-tabelas.html. E a
 * fonte unica dos desenhos. Os testes deste pacote o comparam com o banco e com os outros documentos.
 */
final class ModeloDoDiagrama {

    static final Path ARQUIVO = Path.of("docs", "diagrama-tabelas.html");

    record Campo(String nome, String tipo, boolean pk, boolean nulo, boolean unico, boolean unicoComOutros,
            String fkTabela, String fkCampo) {
    }

    record Tabela(String nome, String schema, Map<String, Campo> campos) {
        boolean visao() {
            return nome.startsWith("V_");
        }
    }

    final JsonNode json;
    /** Pelo nome; as tabelas repetidas (fantasma) de um quadro para outro ficam de fora. */
    final Map<String, Tabela> tabelas = new LinkedHashMap<>();

    private ModeloDoDiagrama(JsonNode json) {
        this.json = json;
        for (JsonNode quadro : json.get("diagramas")) {
            Map<String, String> nomePorId = new LinkedHashMap<>();
            for (JsonNode t : quadro.get("tabelas")) {
                nomePorId.put(t.get("id").asString(), t.get("nome").asString());
            }
            for (JsonNode t : quadro.get("tabelas")) {
                if (t.path("fantasma").asBoolean(false)) {
                    continue;
                }
                Map<String, Campo> campos = new LinkedHashMap<>();
                for (JsonNode c : t.get("campos")) {
                    JsonNode fk = c.path("fk");
                    boolean temFk = fk.isObject();
                    campos.put(c.get("n").asString(), new Campo(c.get("n").asString(), c.get("t").asString(),
                            c.path("pk").asBoolean(false), c.path("nulo").asBoolean(false),
                            c.has("uq") && !c.has("uqCom"), c.has("uqCom"),
                            temFk ? nomePorId.getOrDefault(fk.get("t").asString(), fk.get("t").asString()) : null,
                            temFk ? fk.get("c").asString() : null));
                }
                String nome = t.get("nome").asString();
                if (tabelas.put(nome, new Tabela(nome, t.get("schema").asString(), campos)) != null) {
                    throw new IllegalStateException(nome + " aparece inteira em dois quadros de " + ARQUIVO
                            + ": a segunda precisa de \"fantasma\": true");
                }
            }
        }
    }

    static ModeloDoDiagrama ler() {
        Matcher m = Pattern.compile("<script id=\"modelo\"[^>]*>(.*?)</script>", Pattern.DOTALL).matcher(texto(ARQUIVO));
        if (!m.find()) {
            throw new IllegalStateException("Bloco #modelo nao encontrado em " + ARQUIVO);
        }
        return new ModeloDoDiagrama(JsonMapper.shared().readTree(m.group(1)));
    }

    static String texto(Path arquivo) {
        try {
            return Files.readString(arquivo, StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
