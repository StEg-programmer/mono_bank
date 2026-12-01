package md.mono_bank.notification.service;

import java.util.UUID;
import md.mono_bank.notification.client.CustomerClient;
import md.mono_bank.notification.entity.EmailStatus;
import md.mono_bank.notification.entity.Notification;
import md.mono_bank.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class EmailDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);
    private final NotificationRepository repository;
    private final CustomerClient customer;
    private final JavaMailSender mail;
    private final String from;

    public EmailDeliveryService(NotificationRepository repository, CustomerClient customer,
            JavaMailSender mail, @Value("${app.mail-from:noreply@minibank.local}") String from) {
        this.repository = repository;
        this.customer = customer;
        this.mail = mail;
        this.from = from;
    }

    @Async("notificationExecutor")
    public void deliver(Notification notification) {
        EmailStatus status;
        try {
            String email = customer.email(notification.customerId());
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject(notification.title());
            message.setText(notification.text());
            mail.send(message);
            status = EmailStatus.SENT;
        } catch (Exception e) {
            // Avoid logging message bodies, recipient addresses or upstream error bodies.
            log.warn("Email attempt failed for notification {} ({})",
                    notification.id(), e.getClass().getSimpleName());
            status = EmailStatus.FAILED;
        }
        recordStatus(notification.id(), status);
    }

    void recordStatus(UUID id, EmailStatus status) {
        try {
            repository.updateEmailStatus(id, status);
        } catch (DataAccessException e) {
            // No retries: the original notification remains available, possibly PENDING.
            log.error("Cannot record email status {} for notification {} ({})",
                    status, id, e.getClass().getSimpleName());
        }
    }
}
