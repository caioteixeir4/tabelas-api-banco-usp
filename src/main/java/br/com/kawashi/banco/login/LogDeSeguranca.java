package br.com.kawashi.banco.login;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Grava em LOG_SEGURANCA (schema _LOG) os eventos que mudam a seguranca de uma conta: login,
 * logout, troca de senha, bloqueio, sessao derrubada. A numeracao, a hora e o encadeamento por
 * hash sao do trigger do banco; a API so insere (nao altera nem apaga) e roda na mesma transacao
 * do evento.
 */
@Component
public class LogDeSeguranca {

    private final JdbcTemplate jdbc;
    private final SchemasDoLogin schemas;

    public LogDeSeguranca(JdbcTemplate jdbc, SchemasDoLogin schemas) {
        this.jdbc = jdbc;
        this.schemas = schemas;
    }

    public void registrar(String evento, Long usuarioId, String detalhe, String ip, String feitoPor) {
        jdbc.update("INSERT INTO " + schemas.log("LOG_SEGURANCA")
                + " (EVENTO, USUARIO_ID, DETALHE, IP_ORIGEM, FEITO_POR) VALUES (?, ?, ?, ?, ?)",
                evento, usuarioId, detalhe, ip, feitoPor);
    }

    /** Um acontecimento da conta. {@code metodo}: so na tentativa recusada (SENHA, PASSKEY, SEGUNDO_FATOR...). */
    public record Atividade(String evento, String metodo, String ip, java.time.OffsetDateTime dataHora) {
    }

    /**
     * Os ultimos 50 acontecimentos da conta: a trilha de seguranca e as tentativas recusadas. O detalhe e
     * o autor (ids, nomes internos) ficam so no log: a pessoa ve o que foi, de onde e quando.
     */
    public java.util.List<Atividade> atividade(long usuarioId) {
        return jdbc.query("SELECT EVENTO, METODO, IP_ORIGEM, DATA_HORA FROM ("
                + "SELECT EVENTO, CAST(NULL AS VARCHAR2(20)) AS METODO, IP_ORIGEM, DATA_HORA, ID FROM " + schemas.log("LOG_SEGURANCA")
                + " WHERE USUARIO_ID = ? AND EVENTO <> 'EMAIL_ENVIADO'"
                + " UNION ALL SELECT 'TENTATIVA_RECUSADA', METODO, IP_ORIGEM, DATA_HORA, ID FROM " + schemas.log("TENTATIVA_LOGIN")
                + " WHERE USUARIO_ID = ? AND SUCESSO = FALSE) ORDER BY DATA_HORA DESC, ID DESC FETCH FIRST 50 ROWS ONLY",
                (r, n) -> new Atividade(r.getString(1), r.getString(2), r.getString(3),
                        r.getTimestamp(4).toLocalDateTime().atOffset(java.time.ZoneOffset.UTC)), usuarioId, usuarioId);
    }

    /** Quem fez: o proprio usuario logado, ou a API quando nao ha ninguem logado. */
    public static String quem(Long usuarioId) {
        return usuarioId == null ? "API" : "USUARIO:" + usuarioId;
    }
}
