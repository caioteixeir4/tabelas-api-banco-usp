package br.com.kawashi.banco.pessoa;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import br.com.kawashi.banco.compartilhado.cifra.Mascaras;

/**
 * O documento sai MASCARADO (ex.: {@code ***.456.789-**}). O valor completo so em
 * {@code GET /api/pessoas/{id}/documento}, que fica registrado no log de acesso. O que o cargo de quem
 * pede nao ve vem nulo, com o nome do campo em {@code ocultos} (ver {@link VisaoDePessoas}).
 */
public record PessoaResponse(
        Long id,
        Long empresaId,
        String tipo,
        String natureza,
        String documento,
        String nome,
        BigDecimal participacao,
        String cargo,
        boolean ativa,
        LocalDateTime criadoEm,
        LocalDateTime atualizadoEm,
        List<String> ocultos) {

    public static PessoaResponse de(Pessoa pessoa, VisaoDePessoas visao) {
        boolean funcao = visao.funcao();
        return new PessoaResponse(
                pessoa.getId(),
                pessoa.getEmpresaId(),
                pessoa.getTipo().name(),
                pessoa.getNatureza(),
                visao.documento() ? Mascaras.documento(pessoa.getDocumento()) : null,
                pessoa.getNome(),
                funcao ? pessoa.getParticipacao() : null,
                funcao ? pessoa.getCargo() : null,
                pessoa.isAtiva(),
                pessoa.getCriadoEm(),
                pessoa.getAtualizadoEm(),
                visao.ocultos());
    }
}
