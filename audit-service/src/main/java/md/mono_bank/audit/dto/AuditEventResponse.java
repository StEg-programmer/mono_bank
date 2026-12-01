package md.mono_bank.audit.dto;

import md.mono_bank.audit.entity.AuditEvent;

import java.time.Instant;
import java.util.Map;

public record AuditEventResponse(String id, Instant timestamp, String serviceName, String action,
                                 String userId, String customerId, String resourceId,
                                 Map<String, Object> details) {

    public static AuditEventResponse from(AuditEvent e) {
        return new AuditEventResponse(e.getId(), e.getTimestamp(), e.getServiceName(), e.getAction(),
                e.getUserId(), e.getCustomerId(), e.getResourceId(), e.getDetails());
    }
}
