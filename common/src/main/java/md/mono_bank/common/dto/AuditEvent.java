package md.mono_bank.common.dto;

import java.util.Map;
import java.util.UUID;

public record AuditEvent(String serviceName, String action, UUID userId, UUID customerId,
                         UUID resourceId, Map<String, Object> details) {
}
