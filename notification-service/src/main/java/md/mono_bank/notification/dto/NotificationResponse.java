package md.mono_bank.notification.dto;

import java.time.Instant;
import java.util.UUID;
import md.mono_bank.notification.entity.EmailStatus;
import md.mono_bank.notification.entity.Notification;
import md.mono_bank.notification.entity.NotificationType;

public record NotificationResponse(UUID id, UUID customerId, NotificationType type, String title,
                                   String text, boolean read, EmailStatus emailStatus, Instant createdAt) {
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(notification.id(), notification.customerId(), notification.type(),
                notification.title(), notification.text(), notification.read(), notification.emailStatus(),
                notification.createdAt());
    }
}
