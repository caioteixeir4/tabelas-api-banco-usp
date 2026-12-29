package br.com.kawashi.banco.pessoa;

import br.com.kawashi.banco.autorizacao.Autorizacao;
import br.com.kawashi.banco.autorizacao.Exige;
import br.com.kawashi.banco.autorizacao.Permissoes;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.kawashi.banco.compartilhado.Pagina;
import br.com.kawashi.banco.compartilhado.Paginas;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;

/**
 * Criar e listar sao aninhados na empresa (toda pessoa pertence a uma); operar sobre uma pessoa
 * especifica usa o caminho plano /api/pessoas/{id}.
 */
@RestController
@RequestMapping("/api")
public class PessoaController {

    private final PessoaService servico;
    private final Autorizacao autorizacao;
    private final VisaoDePessoas visao;

    public PessoaController(PessoaService servico, Autorizacao autorizacao, VisaoDePessoas visao) {
        this.servico = servico;
        this.autorizacao = autorizacao;
        this.visao = visao;
    }

    @Exige({Permissoes.PESSOA_GERENCIAR})
    @PostMapping("/empresas/{empresaId}/pessoas")
    public ResponseEntity<PessoaResponse> criar(@PathVariable Long empresaId,
            @Validated({Default.class, PessoaRequest.Cadastro.class}) @RequestBody PessoaRequest dados,
            UriComponentsBuilder uri) {
        Pessoa criada = servico.criar(empresaId, dados);
        URI local = uri.path("/api/pessoas/{id}").buildAndExpand(criada.getId()).toUri();
        return ResponseEntity.created(local).body(PessoaResponse.de(criada, visao));
    }

    @Exige({Permissoes.PESSOA_LER, Permissoes.PESSOA_GERENCIAR})
    @GetMapping("/empresas/{empresaId}/pessoas")
    public Pagina<PessoaResponse> listar(@PathVariable Long empresaId,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) Boolean ativa,
            @PageableDefault(size = 20, sort = "nome") Pageable paginacao) {
        return Pagina.de(servico.listar(empresaId, tipo, ativa, Paginas.seguro(visao.conferirOrdem(paginacao))), p -> PessoaResponse.de(p, visao));
    }

    @Exige({Permissoes.PESSOA_LER, Permissoes.PESSOA_GERENCIAR})
    @GetMapping("/pessoas/{id}")
    public PessoaResponse buscar(@PathVariable Long id) {
        return PessoaResponse.de(servico.buscar(id), visao);
    }

    /**
     * Revela o documento completo. E um caminho separado de proposito: toda consulta fica no log de
     * acesso (LOG_ACESSO) com o caminho /api/pessoas/{id}/documento, entao da para saber quem viu o
     * documento de quem e quando. Exige tambem poder VER o documento mascarado, e alcancar o
     * tipo da pessoa: so "revelar" nao basta para percorrer os ids lendo documentos.
     */
    @Exige({Permissoes.DOCUMENTO_REVELAR})
    @GetMapping("/pessoas/{id}/documento")
    public DocumentoRevelado revelarDocumento(@PathVariable Long id) {
        autorizacao.exigir(Permissoes.PESSOA_LER, Permissoes.PESSOA_GERENCIAR);
        autorizacao.exigir(Permissoes.PESSOA_DOCUMENTO_LER);
        Pessoa pessoa = servico.buscar(id);
        return new DocumentoRevelado(pessoa.getId(), pessoa.getNatureza(), pessoa.getDocumento());
    }

    /** Resposta do "revelar": so o necessario para identificar de quem e o documento. */
    public record DocumentoRevelado(Long id, String natureza, String documento) {
    }

    @Exige({Permissoes.PESSOA_GERENCIAR})
    @PutMapping("/pessoas/{id}")
    public PessoaResponse atualizar(@PathVariable Long id, @Valid @RequestBody PessoaRequest dados) {
        return PessoaResponse.de(servico.atualizar(id, dados), visao);
    }

    @Exige({Permissoes.PESSOA_GERENCIAR})
    @PostMapping("/pessoas/{id}/inativar")
    public PessoaResponse inativar(@PathVariable Long id) {
        return PessoaResponse.de(servico.inativar(id), visao);
    }

    @Exige({Permissoes.PESSOA_GERENCIAR})
    @PostMapping("/pessoas/{id}/reativar")
    public PessoaResponse reativar(@PathVariable Long id) {
        return PessoaResponse.de(servico.reativar(id), visao);
    }

    @Exige({Permissoes.PESSOA_GERENCIAR})
    @DeleteMapping("/pessoas/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        servico.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
