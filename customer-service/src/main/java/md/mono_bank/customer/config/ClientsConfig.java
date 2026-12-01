package md.mono_bank.customer.config;

import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.http.InternalHttp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Клиенты для вызова других сервисов. Адреса берутся из application.yml (services.*). */
@Configuration
public class ClientsConfig {

    @Bean
    public AuditClient auditClient(RestClient.Builder builder, @Value("${services.audit-url}") String url) {
        return new AuditClient(InternalHttp.client(builder, url, 1000, 2000), "customer-service");
    }
}
