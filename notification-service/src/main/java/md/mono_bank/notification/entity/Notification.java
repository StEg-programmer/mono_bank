package md.mono_bank.notification.entity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "notifications")
public record Notification(
        @Id UUID id,
        UUID customerId,
        NotificationType type,
        String title,
        String text,
        boolean read,
        EmailStatus emailStatus,
        Instant createdAt) {
}
