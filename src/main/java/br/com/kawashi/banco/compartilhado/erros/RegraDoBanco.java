package br.com.kawashi.banco.compartilhado.erros;

import java.sql.SQLException;
import java.util.Set;

/** Os erros que as regras do banco levantam (RAISE_APPLICATION_ERROR nos scripts 14 e 18 do repositorio de regras). */
public final class RegraDoBanco {

    /** O autor nao pode fazer a mudanca: sem acesso ou sem a permissao (20117), ou cargo fora do alcance dele (20118). */
    public static final Set<Integer> AUTOR_SEM_PODER = Set.of(20117, 20118);

    private RegraDoBanco() {
    }

    /** O codigo ORA da regra de autorizacao que recusou, ou 0 se o erro e outro. */
    public static int codigo(Throwable erro) {
        SQLException sql = sql(erro);
        return sql == null ? 0 : sql.getErrorCode();
    }

    /** A mensagem que o banco escreveu, sem o "ORA-20103:", ou null se o erro e outro. */
    public static String mensagem(Throwable erro) {
        SQLException sql = sql(erro);
        return sql == null ? null : sql.getMessage() == null ? "" : sql.getMessage().split("\n")[0].replaceFirst("^ORA-\\d+:\\s*", "");
    }

    private static SQLException sql(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && ehDaAutorizacao(sql.getErrorCode())) {
                return sql;
            }
        }
        return null;
    }

    private static boolean ehDaAutorizacao(int codigo) {
        return codigo >= 20101 && codigo <= 20110 || codigo == 20114 || AUTOR_SEM_PODER.contains(codigo);
    }
}
