package br.com.kawashi.banco.auxiliar;

import br.com.kawashi.banco.autorizacao.Autorizacao;
import br.com.kawashi.banco.autorizacao.Permissoes;

import org.springframework.stereotype.Component;

import br.com.kawashi.banco.compartilhado.erros.RecursoNaoEncontradoException;
import br.com.kawashi.banco.compartilhado.erros.RegraDeNegocioException;
import br.com.kawashi.banco.filial.FilialRepository;
import br.com.kawashi.banco.pessoa.PessoaRepository;
import br.com.kawashi.banco.pessoa.TipoDePessoa;
import br.com.kawashi.banco.pessoa.VisaoDePessoas;

/**
 * O que contato e endereco precisam saber do dono: se existe, se esta ativo, e a trava na linha
 * dele. A trava serializa as alteracoes dos contatos (ou enderecos) de um mesmo dono: o banco nao
 * tem como impedir dois "principais", entao sem ela dois pedidos simultaneos poderiam gravar dois.
 */
@Component
public class Donos {

    private final FilialRepository filiais;
    private final PessoaRepository pessoas;
    private final Autorizacao autorizacao;
    private final VisaoDePessoas visao;

    public Donos(FilialRepository filiais, PessoaRepository pessoas, Autorizacao autorizacao, VisaoDePessoas visao) {
        this.filiais = filiais;
        this.pessoas = pessoas;
        this.autorizacao = autorizacao;
        this.visao = visao;
    }

    /**
     * Leitura: o dono precisa existir e ser da empresa da sessao (404), e o perfil precisa ler esse
     * tipo de dono (FILIAL_LER ou PESSOA_LER; quem gerencia tambem le). Quando o dono e uma pessoa, o
     * cargo precisa tambem alcancar o tipo dela (404) e ver o dado pedido: {@code dadoDaPessoa} e
     * PESSOA_CONTATO_LER ou PESSOA_ENDERECO_LER. O dado das filiais vem com o FILIAL_LER.
     */
    public void exigirQueExiste(Dono dono, String dadoDaPessoa) {
        if (dono.tipo() == Dono.Tipo.FILIAL) {
            conferirFilial(dono, filiais.findById(dono.id()).orElseThrow(() -> naoEncontrado(dono)).getEmpresaId(), false);
        } else {
            var pessoa = pessoas.findById(dono.id()).orElseThrow(() -> naoEncontrado(dono));
            conferirPessoa(dono, pessoa.getEmpresaId(), pessoa.getTipo(), dadoDaPessoa, false);
        }
    }

    /**
     * Escrita: trava a linha do dono ate o fim da transacao, confere a empresa e a permissao de
     * gerenciar (FILIAL_GERENCIAR ou PESSOA_GERENCIAR). Quem nao ve o dado da pessoa tambem nao mexe
     * nele. Devolve se o dono esta ativo.
     */
    public boolean travar(Dono dono, String dadoDaPessoa) {
        if (dono.tipo() == Dono.Tipo.FILIAL) {
            var filial = filiais.buscarTravando(dono.id()).orElseThrow(() -> naoEncontrado(dono));
            conferirFilial(dono, filial.getEmpresaId(), true);
            return filial.isAtiva();
        }
        var pessoa = pessoas.buscarTravando(dono.id()).orElseThrow(() -> naoEncontrado(dono));
        conferirPessoa(dono, pessoa.getEmpresaId(), pessoa.getTipo(), dadoDaPessoa, true);
        return pessoa.isAtiva();
    }

    private void conferirFilial(Dono dono, Long empresa, boolean escrita) {
        Autorizacao.conferirEmpresa(empresa, "Filial", dono.id());
        if (escrita) {
            autorizacao.exigir(Permissoes.FILIAL_GERENCIAR);
        } else {
            autorizacao.exigir(Permissoes.FILIAL_LER, Permissoes.FILIAL_GERENCIAR);
        }
    }

    private void conferirPessoa(Dono dono, Long empresa, TipoDePessoa tipo, String dado, boolean escrita) {
        Autorizacao.conferirEmpresa(empresa, "Pessoa", dono.id());
        visao.exigirAlcance(tipo, dono.id());
        if (escrita) {
            autorizacao.exigir(Permissoes.PESSOA_GERENCIAR);
        } else {
            autorizacao.exigir(Permissoes.PESSOA_LER, Permissoes.PESSOA_GERENCIAR);
        }
        autorizacao.exigir(dado);
    }

    /** Criacao: alem de travar, exige dono ativo (422). */
    public void travarAtivo(Dono dono, String oQue, String dadoDaPessoa) {
        if (!travar(dono, dadoDaPessoa)) {
            throw new RegraDeNegocioException("Não é possível cadastrar " + oQue + " para " + dono.descricao()
                    + ", que está inativa. Reative antes.");
        }
    }

    private static RecursoNaoEncontradoException naoEncontrado(Dono dono) {
        return new RecursoNaoEncontradoException(dono.tipo() == Dono.Tipo.FILIAL ? "Filial" : "Pessoa", dono.id());
    }
}
