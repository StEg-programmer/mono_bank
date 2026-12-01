package md.mono_bank.audit.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Одно событие журнала (коллекция audit_events в MongoDB).
 * id храним строками: так проще искать и не зависим от формата UUID в Mongo.
 * Событие только добавляется: изменять и удалять его нельзя (таких эндпоинтов нет).
 */
@Document(collection = "audit_events")
public class AuditEvent {

    @Id
    private String id;
    private Instant timestamp;
    private String serviceName;
    private String action;
    private String userId;
    private String customerId;
    private String resourceId;
    private Map<String, Object> details;

    protected AuditEvent() {
    }

    public AuditEvent(String serviceName, String action, String userId, String customerId,
                      String resourceId, Map<String, Object> details) {
        this.timestamp = Instant.now();
        this.serviceName = serviceName;
        this.action = action;
        this.userId = userId;
        this.customerId = customerId;
        this.resourceId = resourceId;
        this.details = details;
    }

    public String getId() { return id; }
    public Instant getTimestamp() { return timestamp; }
    public String getServiceName() { return serviceName; }
    public String getAction() { return action; }
    public String getUserId() { return userId; }
    public String getCustomerId() { return customerId; }
    public String getResourceId() { return resourceId; }
    public Map<String, Object> getDetails() { return details; }
}
