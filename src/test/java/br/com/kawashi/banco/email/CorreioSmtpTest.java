package br.com.kawashi.banco.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** O envio sai em outra thread, na ordem, e o que esta na fila nao se perde quando a API encerra. */
@Timeout(20)
class CorreioSmtpTest {

    private final CountDownLatch servidorLiberado = new CountDownLatch(1);
    private final List<String> chegaram = new CopyOnWriteArrayList<>();

    /** Um servidor de e-mail travado ate ser liberado, e que recusa a mensagem "ruim". */
    private final CorreioSmtp correio = new CorreioSmtp(new JavaMailSenderImpl() {
        @Override
        public void send(SimpleMailMessage m) {
            try {
                servidorLiberado.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            if ("ruim".equals(m.getSubject())) {
                throw new MailSendException("recusada");
            }
            chegaram.add(m.getSubject());
        }
    }, "nao-responda@teste.kawashi.invalid");

    @Test
    void servidorDeEmailLentoNaoSeguraQuemPediuENadaSePerdeAoEncerrar() throws Exception {
        long inicio = System.nanoTime();
        for (String assunto : List.of("um", "ruim", "dois")) {
            correio.enviar(new Correio.Mensagem("a@teste.kawashi.invalid", assunto, "texto", "AVISO"));
        }
        assertThat((System.nanoTime() - inicio) / 1_000_000).isLessThan(2_000);
        assertThat(chegaram).isEmpty();

        servidorLiberado.countDown();
        correio.encerrar();
        assertThat(chegaram).containsExactly("um", "dois");  // a recusada nao derruba as seguintes
        correio.enviar(new Correio.Mensagem("a@teste.kawashi.invalid", "tarde", "texto", "AVISO"));  // encerrada: so avisa no log
        assertThat(chegaram).containsExactly("um", "dois");
    }
}
