package br.com.kawashi.banco.autorizacao;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import br.com.kawashi.banco.compartilhado.erros.AcessoNegadoException;
import br.com.kawashi.banco.login.ServicoDeSenha;
import br.com.kawashi.banco.login.SessaoAtual;
import br.com.kawashi.banco.login.Termos;
import br.com.kawashi.banco.login.Tokens;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Confere a regra de acesso ({@link Exige}) de cada rota de /api antes do controlador. Roda depois
 * dos filtros (o token ja foi conferido). /api/auth fica de fora: e o proprio login, com regras
 * no {@code AutenticacaoFilter}.
 *
 * <p>Antes da regra, o aceite dos termos vigentes ({@link Termos}): com pendencia, 403 "Aceite os
 * termos" em qualquer rota de negocio. Depois, o 2FA de quem virou administrador (ou recebeu uma
 * liberacao dele) com a sessao de senha ja aberta ({@link ServicoDeSenha#faltaO2fa}): 403 "Ative o 2FA".
 *
 * <p>Rota de /api SEM a marca {@code @Exige} e recusada (403) e o erro vai para o log: a regra
 * esquecida fecha a rota, nunca abre.
 */
@Configuration
public class FiltroDePermissao implements HandlerInterceptor, WebMvcConfigurer {

    private static final Logger LOG = LoggerFactory.getLogger(FiltroDePermissao.class);

    private final Autorizacao autorizacao;
    private final Termos termos;
    private final ServicoDeSenha senhas;

    public FiltroDePermissao(Autorizacao autorizacao, Termos termos, ServicoDeSenha senhas) {
        this.senhas = senhas;
        this.autorizacao = autorizacao;
        this.termos = termos;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/auth/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest requisicao, HttpServletResponse resposta, Object alvo) {
        if (!(alvo instanceof HandlerMethod metodo)) {
            return true;  // 404/405 do proprio Spring: nao ha controlador a proteger
        }
        Exige regra = metodo.getMethodAnnotation(Exige.class);
        if (regra == null) {
            LOG.error("Rota sem regra de acesso (@Exige): {}.{}", metodo.getBeanType().getSimpleName(), metodo.getMethod().getName());
            throw new AcessoNegadoException("Sem permissão", "Esta rota não tem regra de acesso definida.");
        }
        Tokens.Sessao sessao = SessaoAtual.de(requisicao)
                .orElseThrow(() -> new AcessoNegadoException("Sem permissão", "Pedido sem sessão."));
        if (termos.temPendencia(sessao.usuarioId())) {
            // LGPD: sem o aceite das versoes vigentes, nada de negocio (nem da plataforma).
            throw new AcessoNegadoException("Aceite os termos", "Aceite os termos de uso e a política de privacidade vigentes (/api/auth/termos).");
        }
        if (senhas.faltaO2fa(sessao)) {
            // Virou administrador, ou o cargo ganhou uma liberacao, com a sessao de senha ja aberta: sem o 2FA, nao usa o poder.
            throw new AcessoNegadoException("Ative o 2FA", "Quem cuida do acesso de outras pessoas precisa do segundo fator: ative o app autenticador para continuar.");
        }
        if (regra.adminPlataforma()) {
            if (!autorizacao.ehAdminPlataforma(sessao.usuarioId())) {
                throw new AcessoNegadoException("Sem permissão", "Só o administrador da plataforma faz isto.");
            }
            exigirConfirmacao(regra, sessao);
            return true;
        }
        if (sessao.empresaId() == null) {
            throw new AcessoNegadoException("Escolha a empresa", "Escolha em qual empresa vai trabalhar (/api/auth/empresa).");
        }
        if (!regra.noServico()) {
            autorizacao.exigir(regra.value());
        }
        exigirConfirmacao(regra, sessao);
        return true;
    }

    /** Rota que da poder: a passkey tem de ter sido usada ha pouco nesta sessao (403 "Confirme com sua passkey"). */
    private static void exigirConfirmacao(Exige regra, Tokens.Sessao sessao) {
        if (regra.confirmar() && !sessao.confirmadaAgora()) {
            throw new br.com.kawashi.banco.compartilhado.erros.ConfirmacaoNecessariaException();
        }
    }
}
