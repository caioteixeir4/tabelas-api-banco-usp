package br.com.kawashi.banco.pessoa;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import br.com.kawashi.banco.autorizacao.Autorizacao;
import br.com.kawashi.banco.autorizacao.Permissoes;
import br.com.kawashi.banco.compartilhado.erros.AcessoNegadoException;
import br.com.kawashi.banco.compartilhado.erros.ParametroInvalidoException;
import br.com.kawashi.banco.compartilhado.erros.RecursoNaoEncontradoException;

/**
 * O que o cargo de quem pede deixa ver das PESSOAS da empresa. O administrador da empresa escolhe,
 * cargo por cargo. PESSOA_LER da so o nome, o tipo, a natureza e a situacao; o resto e uma permissao
 * por dado, e uma por tipo de pessoa:
 * <ul>
 *   <li>pessoa de um TIPO que o cargo nao alcanca responde 404, como se nao existisse, e nao entra nas
 *       listas nem no total delas;</li>
 *   <li>DADO que o cargo nao ve nao sai na resposta: o campo vem nulo e o nome dele vai em
 *       {@code ocultos} (para a tela distinguir "nao tem" de "voce nao ve");</li>
 *   <li>dado oculto tambem nao vira pista: nao ordena a lista, e quem altera a pessoa nao mexe nele.</li>
 * </ul>
 * Falha fechada: sem sessao, ou com o banco sem estas permissoes, nada aparece.
 *
 * <p>Dado novo numa pessoa (um limite de credito, um faturamento): crie a permissao dele no
 * 14_autorizacao.sql, a constante em {@link Permissoes}, e trate o campo aqui e no
 * {@link PessoaResponse}. O {@code VisaoDePessoasApiTest} acusa campo novo que ninguem classificou.
 */
@Component
public class VisaoDePessoas {

    /** Os campos por que qualquer cargo que le pessoas pode ordenar a lista. */
    private static final Set<String> ORDENAVEIS = Set.of("id", "nome", "tipo", "natureza", "ativa", "criadoEm", "atualizadoEm");

    private final Autorizacao autorizacao;

    public VisaoDePessoas(Autorizacao autorizacao) {
        this.autorizacao = autorizacao;
    }

    public boolean documento() {
        return autorizacao.pode(Permissoes.PESSOA_DOCUMENTO_LER);
    }

    /** Cargo do colaborador e participacao do socio. */
    public boolean funcao() {
        return autorizacao.pode(Permissoes.PESSOA_FUNCAO_LER);
    }

    public boolean alcanca(TipoDePessoa tipo) {
        return autorizacao.pode(permissaoDoTipo(tipo));
    }

    public List<TipoDePessoa> tipos() {
        return Arrays.stream(TipoDePessoa.values()).filter(this::alcanca).toList();
    }

    /** Pessoa de tipo que o cargo nao alcanca: 404, sem confirmar que ela existe. */
    public void exigirAlcance(TipoDePessoa tipo, Object id) {
        if (!alcanca(tipo)) {
            throw new RecursoNaoEncontradoException("Pessoa", id);
        }
    }

    /** Cadastro: aqui nao ha o que esconder (a pessoa ainda nao existe), entao o erro diz o motivo. */
    public void exigirCadastro(TipoDePessoa tipo) {
        if (!alcanca(tipo)) {
            throw new AcessoNegadoException("Sem permissão", "O seu cargo não alcança pessoas do tipo " + tipo + ".");
        }
        if (tipo == TipoDePessoa.SOCIO && !funcao()) {
            // A regra dos 100% responderia quanto os outros socios tem.
            throw new AcessoNegadoException("Sem permissão",
                    "O seu cargo não vê a participação dos sócios, então não pode cadastrar sócio.");
        }
    }

    /** Os nomes dos campos da resposta que este cargo nao ve. */
    public List<String> ocultos() {
        List<String> nomes = new ArrayList<>();
        if (!documento()) {
            nomes.add("documento");
        }
        if (!funcao()) {
            nomes.add("participacao");
            nomes.add("cargo");
        }
        return nomes;
    }

    /**
     * Ordenar por um dado oculto contaria a ordem dele. A lista e do que PODE (nao do que nao pode): o
     * Spring aceita o nome do campo escrito de varios jeitos, e um deles escaparia de uma proibicao.
     */
    public Pageable conferirOrdem(Pageable paginacao) {
        if (documento() && funcao()) {
            return paginacao;
        }
        Set<String> podem = new LinkedHashSet<>(ORDENAVEIS);
        if (funcao()) {
            podem.add("cargo");
            podem.add("participacao");
        }
        for (Sort.Order ordem : paginacao.getSort()) {
            if (!podem.contains(ordem.getProperty())) {
                throw new ParametroInvalidoException("O seu cargo não pode ordenar as pessoas por este campo.");
            }
        }
        return paginacao;
    }

    private static String permissaoDoTipo(TipoDePessoa tipo) {
        return switch (tipo) {
            case CLIENTE -> Permissoes.TIPO_CLIENTE;
            case COLABORADOR -> Permissoes.TIPO_COLABORADOR;
            case SOCIO -> Permissoes.TIPO_SOCIO;
            case FORNECEDOR -> Permissoes.TIPO_FORNECEDOR;
        };
    }
}
