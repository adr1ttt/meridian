package dev.meridian.notification;

import dev.meridian.notification.NotificationStore.PendingEmail;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Separate from the Kafka listener, so a mail server outage does not hold up the topic. */
@Component
class EmailSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final NotificationStore notifications;
    private final JavaMailSender mail;
    private final NotificationProperties properties;
    private final TransactionTemplate transaction;

    EmailSender(NotificationStore notifications, JavaMailSender mail, NotificationProperties properties,
                TransactionTemplate transaction) {
        this.notifications = notifications;
        this.mail = mail;
        this.properties = properties;
        this.transaction = transaction;
    }

    @Scheduled(fixedDelay = 2, timeUnit = TimeUnit.SECONDS)
    void sendPending() {
        // One transaction per email, so a crash can repeat one of them at most.
        while (Boolean.TRUE.equals(transaction.execute(status -> sendNext()))) {
            log.debug("Looking for another email");
        }
    }

    private boolean sendNext() {
        Optional<PendingEmail> next = notifications.lockNextUnsent();
        next.ifPresent(email -> {
            try {
                mail.send(message(email));
                notifications.markEmailed(email.id());
            } catch (MailException e) {
                log.warn("Could not send email {}: {}", email.id(), e.getMessage());
                notifications.postponeEmail(email.id());
            }
        });
        return next.isPresent();
    }

    private SimpleMailMessage message(PendingEmail email) {
        var message = new SimpleMailMessage();
        message.setFrom(properties.from());
        message.setTo(email.email());
        message.setSubject(email.title());
        message.setText(email.body() + "\n\nSee the order: " + properties.storeUrl() + "/orders/" + email.orderId());
        return message;
    }
}
