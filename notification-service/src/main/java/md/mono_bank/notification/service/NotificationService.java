package md.mono_bank.notification.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import md.mono_bank.notification.dto.CreateNotificationRequest;
import md.mono_bank.notification.entity.EmailStatus;
import md.mono_bank.notification.entity.Notification;
import md.mono_bank.notification.repository.NotificationRepository;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    private final EmailDeliveryService delivery;

    public NotificationService(NotificationRepository repository, EmailDeliveryService delivery) {
        this.repository = repository;
        this.delivery = delivery;
    }

    public Notification create(CreateNotificationRequest request) {
        Notification saved = repository.insert(new Notification(UUID.randomUUID(),
                request.customerId(), request.type(), request.title(), request.text(),
                false, EmailStatus.PENDING, Instant.now()));
        try {
            // Separate proxied bean: scheduling happens only after insert has succeeded.
            delivery.deliver(saved);
        } catch (TaskRejectedException e) {
            delivery.recordStatus(saved.id(), EmailStatus.FAILED);
        }
        // Immutable acceptance snapshot; background delivery cannot mutate the response.
        return saved;
    }

    public List<Notification> list(UUID customerId) {
        return repository.findByCustomerId(customerId);
    }

    public Notification markRead(UUID id, UUID customerId) {
        return repository.markRead(id, customerId).orElseThrow(NotificationNotFoundException::new);
    }
}
