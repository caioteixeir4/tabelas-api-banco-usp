package br.com.kawashi.banco.autorizacao;

/**
 * Os codigos de permissao (tabela PERMISSAO, criada pelo repositorio de regras em
 * 14_autorizacao.sql). Permissao nova e uma linha nova la e uma constante nova aqui.
 */
public final class Permissoes {

    public static final String EMPRESA_LER = "EMPRESA_LER";
    public static final String EMPRESA_ALTERAR = "EMPRESA_ALTERAR";
    public static final String FILIAL_LER = "FILIAL_LER";
    public static final String FILIAL_GERENCIAR = "FILIAL_GERENCIAR";
    public static final String PESSOA_LER = "PESSOA_LER";
    public static final String PESSOA_GERENCIAR = "PESSOA_GERENCIAR";
    /** Um dado das pessoas em cada uma; o que o cargo nao ve nao sai na resposta (ver VisaoDePessoas). */
    public static final String PESSOA_DOCUMENTO_LER = "PESSOA_DOCUMENTO_LER";
    public static final String PESSOA_CONTATO_LER = "PESSOA_CONTATO_LER";
    public static final String PESSOA_ENDERECO_LER = "PESSOA_ENDERECO_LER";
    /** O cargo do colaborador e a participacao do socio. */
    public static final String PESSOA_FUNCAO_LER = "PESSOA_FUNCAO_LER";
    /** Quais tipos de pessoa o cargo alcanca, para ver e para gerenciar. */
    public static final String TIPO_CLIENTE = "TIPO_CLIENTE";
    public static final String TIPO_COLABORADOR = "TIPO_COLABORADOR";
    public static final String TIPO_SOCIO = "TIPO_SOCIO";
    public static final String TIPO_FORNECEDOR = "TIPO_FORNECEDOR";
    /** O valor inteiro, no lugar da mascara (cada consulta fica no LOG_ACESSO). */
    public static final String DOCUMENTO_REVELAR = "DOCUMENTO_REVELAR";
    public static final String CONTATO_REVELAR = "CONTATO_REVELAR";
    /**
     * As duas que dao poder sobre os outros. O ADMINISTRADOR tem as duas e pode libera-las, juntas ou
     * separadas, a um cargo da empresa; so ele as da ou tira (PERMISSAO.SO_ADMIN_LIBERA). Quem as recebe so
     * mexe no que esta ao alcance do cargo dele (ver Autorizacao.cargosAoAlcance).
     */
    /** Cuidar dos usuarios: criar, convidar, tirar e devolver o acesso. */
    public static final String USUARIO_GERENCIAR = "USUARIO_GERENCIAR";
    /** Cuidar dos cargos: criar, editar, desativar e trocar o cargo de quem ja tem acesso. */
    public static final String PERFIL_GERENCIAR = "PERFIL_GERENCIAR";

    private Permissoes() {
    }
}
