package md.mono_bank.common;

import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.dto.AuditEvent;
import md.mono_bank.common.dto.NotificationCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Best-effort calls made only after the business transaction has committed. */
public class Events {
    private static final Logger LOG = LoggerFactory.getLogger(Events.class);
    private final RemoteApi transport;
    private final String notificationUrl;
    private final String auditUrl;
    private final String serviceName;

    public Events(RemoteApi transport, String notificationUrl, String auditUrl, String serviceName) {
        this.transport = transport;
        this.notificationUrl = notificationUrl;
        this.auditUrl = auditUrl;
        this.serviceName = serviceName;
    }

    public void audit(UUID userId, UUID customerId, String action, UUID resourceId, Map<String, Object> details) {
        var event = new AuditEvent(serviceName, action, userId, customerId, resourceId, details);
        try {
            transport.send(auditUrl, "/internal/audit", event);
        } catch (Exception exception) {
            LOG.warn("Audit event {} was not delivered ({})", action, exception.getClass().getSimpleName());
        }
    }

    public void emit(UUID userId, UUID customerId, String type, String title, String text,
            String action, UUID resourceId, Map<String, Object> details) {
        try {
            transport.send(notificationUrl, "/internal/notifications",
                    new NotificationCommand(customerId, type, title, text));
        } catch (Exception exception) {
            LOG.warn("Notification {} was not delivered ({})", type, exception.getClass().getSimpleName());
        }
        audit(userId, customerId, action, resourceId, details);
    }
}
