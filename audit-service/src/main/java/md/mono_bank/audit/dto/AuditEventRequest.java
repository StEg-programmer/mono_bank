package md.mono_bank.audit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

/** То же, что отправляет AuditClient из common. */
public record AuditEventRequest(
        @NotBlank @Size(max = 60) String serviceName,
        @NotBlank @Size(max = 60) String action,
        UUID userId,
        UUID customerId,
        UUID resourceId,
        Map<String, Object> details
) {
}
