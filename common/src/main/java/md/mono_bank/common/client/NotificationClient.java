package md.mono_bank.common.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Отправка уведомления (POST /internal/notifications, сервис разработчика B).
 * НИКОГДА не бросает исключение: деньги важнее письма (ТЗ, раздел 7.6).
 */
public class NotificationClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationClient.class);

    private final RestClient rest;

    public NotificationClient(RestClient rest) {
        this.rest = rest;
    }

    public void send(UUID customerId, String type, String title, String text) {
        try {
            rest.post()
                    .uri("/internal/notifications")
                    .body(new NotificationRequest(customerId, type, title, text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Уведомление не отправлено: customer={}, type={}, error={}", customerId, type, e.getMessage());
        }
    }

    public record NotificationRequest(UUID customerId, String type, String title, String text) {
    }
}
