package md.mono_bank.common.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

/**
 * Отправка события в Audit (POST /internal/audit).
 * НИКОГДА не бросает исключение: если Audit недоступен, основная операция всё равно успешна,
 * событие только пишется в лог (ТЗ, раздел 7.6). Пароли и токены в details не класть!
 */
public class AuditClient {

    private static final Logger log = LoggerFactory.getLogger(AuditClient.class);

    private final RestClient rest;
    private final String serviceName;

    /** rest — клиент с короткими таймаутами (1 с / 2 с), см. InternalHttp.client(...). */
    public AuditClient(RestClient rest, String serviceName) {
        this.rest = rest;
        this.serviceName = serviceName;
    }

    public void log(String action, UUID userId, UUID customerId, UUID resourceId, Map<String, Object> details) {
        try {
            rest.post()
                    .uri("/internal/audit")
                    .body(new AuditEventRequest(serviceName, action, userId, customerId, resourceId, details))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Audit-событие не отправлено: action={}, resource={}, error={}", action, resourceId, e.getMessage());
        }
    }

    public void log(String action, UUID userId, UUID customerId, UUID resourceId) {
        log(action, userId, customerId, resourceId, Map.of());
    }

    public record AuditEventRequest(String serviceName, String action, UUID userId, UUID customerId,
                                    UUID resourceId, Map<String, Object> details) {
    }
}
