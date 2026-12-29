package br.com.kawashi.banco.email;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.annotation.PreDestroy;

/**
 * O correio de verdade, por SMTP ({@code MAIL_HOST}/{@code MAIL_PORT}; no desenvolvimento, o Mailpit
 * do repositorio de regras). Dentro de uma transacao, o envio fica para DEPOIS do commit: se a
 * transacao for desfeita, nada sai. O envio roda em outra thread: um servidor de e-mail lento nao segura
 * a resposta (e o tempo dela nao conta se havia conta para avisar). Ao encerrar, a API espera ate 10
 * segundos pelo que ainda esta na fila. Falha no envio vai para o log da aplicacao (sem endereco nem
 * texto) e nao desfaz o que ja foi gravado: o administrador pode pedir outro convite.
 */
@Component
public class CorreioSmtp implements Correio {

    private static final Logger LOG = LoggerFactory.getLogger(CorreioSmtp.class);

    private final JavaMailSender smtp;
    private final String remetente;
    /** Uma thread: as mensagens saem na ordem. Fila limitada: se o servidor de e-mail parar, a memoria nao cresce sem fim. */
    private final ThreadPoolExecutor fila = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1000),
            Thread.ofPlatform().name("correio").daemon(true).factory());

    public CorreioSmtp(JavaMailSender smtp, @Value("${app.email.remetente}") String remetente) {
        this.smtp = smtp;
        this.remetente = remetente;
    }

    @Override
    public void enviar(Mensagem mensagem) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enfileirar(mensagem);
                }
            });
        } else {
            enfileirar(mensagem);
        }
    }

    @PreDestroy
    void encerrar() throws InterruptedException {
        fila.shutdown();
        if (!fila.awaitTermination(10, TimeUnit.SECONDS)) {
            LOG.warn("Encerrando com {} e-mail(s) ainda na fila", fila.getQueue().size());
        }
    }

    private void enfileirar(Mensagem mensagem) {
        try {
            fila.execute(() -> mandar(mensagem));
        } catch (RejectedExecutionException cheia) {
            LOG.warn("E-mail {} nao enviado: fila cheia ou API encerrando", mensagem.tipo());
        }
    }

    private void mandar(Mensagem mensagem) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(remetente);
        m.setTo(mensagem.para());
        m.setSubject(mensagem.assunto());
        m.setText(mensagem.texto());
        try {
            smtp.send(m);
        } catch (RuntimeException e) {
            LOG.warn("E-mail {} nao enviado: {}", mensagem.tipo(), e.getClass().getSimpleName());
        }
    }
}
