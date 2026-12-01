package md.mono_bank.account.config;

import md.mono_bank.account.client.CurrencyClient;
import md.mono_bank.account.client.LimitClient;
import md.mono_bank.account.client.ValidationClient;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.http.InternalHttp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.ZoneId;

@Configuration
public class ClientsConfig {

    @Bean
    public ValidationClient validationClient(RestClient.Builder b, @Value("${services.validation-url}") String url) {
        return new ValidationClient(InternalHttp.client(b, url));
    }

    @Bean
    public LimitClient limitClient(RestClient.Builder b, @Value("${services.limit-url}") String url) {
        return new LimitClient(InternalHttp.client(b, url));
    }

    @Bean
    public CurrencyClient currencyClient(RestClient.Builder b, @Value("${services.currency-url}") String url) {
        return new CurrencyClient(InternalHttp.client(b, url));
    }

    @Bean
    public NotificationClient notificationClient(RestClient.Builder b, @Value("${services.notification-url}") String url) {
        return new NotificationClient(InternalHttp.client(b, url, 1000, 2000));
    }

    @Bean
    public AuditClient auditClient(RestClient.Builder b, @Value("${services.audit-url}") String url) {
        return new AuditClient(InternalHttp.client(b, url, 1000, 2000), "account-service");
    }

    /** Часовой пояс для границы суток (суточный лимит, выписка). По умолчанию Europe/Chisinau. */
    @Bean
    public ZoneId dayZone(@Value("${app.day-zone}") String zone) {
        return ZoneId.of(zone);
    }
}
