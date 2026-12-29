package br.com.kawashi.banco.login;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import br.com.kawashi.banco.compartilhado.Ips;

/**
 * "Confiar neste computador": depois do codigo do 2FA, a pessoa pode marcar o computador. Ele
 * recebe um segredo ("kwd_" + 32 bytes) que o BFF guarda num cookie HttpOnly e manda a API no
 * cabecalho {@value #CABECALHO}; no banco fica so o SHA-256. Por DISPOSITIVO_CONFIAVEL_DIAS, a senha
 * basta nesse computador, enquanto ele estiver na mesma rede. Trocar a senha, desativar o 2FA, usar um
 * codigo de recuperacao ou "sair de todos" revoga todos.
 *
 * <p>Quem confiou, quando e de onde nao muda, e revogado nao volta (gatilho do banco, ORA-20115);
 * confiar e revogar vao sozinhos para o LOG_SEGURANCA.
 */
@Component
public class DispositivosConfiaveis {

    public static final String PREFIXO = "kwd_";
    public static final String CABECALHO = "X-Kawashi-Dispositivo";

    public enum Situacao { CONFIAVEL, DESCONHECIDO, OUTRA_REDE }

    private final JdbcTemplate jdbc;
    private final SchemasDoLogin schemas;

    public DispositivosConfiaveis(JdbcTemplate jdbc, SchemasDoLogin schemas) {
        this.jdbc = jdbc;
        this.schemas = schemas;
    }

    /** Marca o computador como confiavel e devolve o segredo (a unica vez em que ele existe em claro). */
    public String confiar(long usuarioId, String nome, String ip, int dias) {
        String segredo = PREFIXO + Aleatorio.base64Url32();
        jdbc.update("INSERT INTO " + schemas.sessao("DISPOSITIVO_CONFIAVEL") + " (USUARIO_ID, TOKEN_HASH, NOME, IP_ORIGEM, EXPIRA_EM)"
                + " VALUES (?, ?, ?, ?, SYS_EXTRACT_UTC(SYSTIMESTAMP) + NUMTODSINTERVAL(?, 'DAY'))",
                usuarioId, Aleatorio.sha256(segredo), nome, ip, dias);
        return segredo;
    }

    /**
     * O computador e de confianca PARA ESTE usuario (segredo de outra conta nao serve) e esta na rede em
     * que foi marcado ({@link Ips#mesmaRede}): um cookie copiado e usado de outro lugar nao dispensa o
     * codigo do 2FA. A confianca nao e revogada: de volta a rede de antes, vale de novo. Registra o uso.
     */
    public Situacao situacao(String segredo, long usuarioId, String ip) {
        if (segredo == null || !segredo.matches("kwd_[A-Za-z0-9_-]{43}")) {
            return Situacao.DESCONHECIDO;
        }
        Optional<Object[]> achado = jdbc.query("SELECT ID, IP_ORIGEM FROM " + schemas.sessao("DISPOSITIVO_CONFIAVEL")
                + " WHERE TOKEN_HASH = ? AND USUARIO_ID = ? AND REVOGADO_EM IS NULL AND EXPIRA_EM > SYS_EXTRACT_UTC(SYSTIMESTAMP)",
                (r, n) -> new Object[] {r.getLong(1), r.getString(2)}, Aleatorio.sha256(segredo), usuarioId).stream().findFirst();
        if (achado.isEmpty()) {
            return Situacao.DESCONHECIDO;
        }
        if (!Ips.mesmaRede((String) achado.get()[1], ip)) {
            return Situacao.OUTRA_REDE;
        }
        jdbc.update("UPDATE " + schemas.sessao("DISPOSITIVO_CONFIAVEL") + " SET ULTIMO_USO_EM = SYS_EXTRACT_UTC(SYSTIMESTAMP) WHERE ID = ?",
                achado.get()[0]);
        return Situacao.CONFIAVEL;
    }

    /** Os computadores de confianca ainda validos do usuario (sem o segredo, claro). */
    public List<Map<String, Object>> listar(long usuarioId) {
        return jdbc.query("SELECT ID, NOME, IP_ORIGEM, CRIADO_EM, ULTIMO_USO_EM, EXPIRA_EM FROM " + schemas.sessao("DISPOSITIVO_CONFIAVEL")
                + " WHERE USUARIO_ID = ? AND REVOGADO_EM IS NULL AND EXPIRA_EM > SYS_EXTRACT_UTC(SYSTIMESTAMP) ORDER BY CRIADO_EM DESC",
                (r, n) -> {
                    Map<String, Object> d = new java.util.LinkedHashMap<>();
                    d.put("id", r.getLong(1));
                    d.put("nome", r.getString(2));
                    d.put("ip", r.getString(3));
                    d.put("criadoEm", utc(r.getTimestamp(4)));
                    d.put("ultimoUsoEm", utc(r.getTimestamp(5)));
                    d.put("expiraEm", utc(r.getTimestamp(6)));
                    return d;
                }, usuarioId);
    }

    /** Revoga um computador do usuario. Falso se nao existe, e de outro, ou ja foi revogado. */
    public boolean revogar(long usuarioId, long id) {
        return jdbc.update("UPDATE " + schemas.sessao("DISPOSITIVO_CONFIAVEL") + " SET REVOGADO_EM = SYS_EXTRACT_UTC(SYSTIMESTAMP)"
                + " WHERE ID = ? AND USUARIO_ID = ? AND REVOGADO_EM IS NULL", id, usuarioId) == 1;
    }

    /** Revoga todos os computadores de confianca do usuario. Devolve quantos. */
    public int revogarTodos(long usuarioId) {
        return jdbc.update("UPDATE " + schemas.sessao("DISPOSITIVO_CONFIAVEL") + " SET REVOGADO_EM = SYS_EXTRACT_UTC(SYSTIMESTAMP)"
                + " WHERE USUARIO_ID = ? AND REVOGADO_EM IS NULL", usuarioId);
    }

    private static java.time.OffsetDateTime utc(java.sql.Timestamp t) {
        return t == null ? null : t.toLocalDateTime().atOffset(java.time.ZoneOffset.UTC);
    }
}
