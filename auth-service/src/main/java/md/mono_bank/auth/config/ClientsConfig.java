package md.mono_bank.auth.config;

import md.mono_bank.auth.client.CustomerClient;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.http.InternalHttp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.RestClient;

@Configuration
public class ClientsConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CustomerClient customerClient(RestClient.Builder builder, @Value("${services.customer-url}") String url) {
        return new CustomerClient(InternalHttp.client(builder, url));
    }

    @Bean
    public NotificationClient notificationClient(RestClient.Builder builder,
                                                 @Value("${services.notification-url}") String url) {
        return new NotificationClient(InternalHttp.client(builder, url, 1000, 2000));
    }

    @Bean
    public AuditClient auditClient(RestClient.Builder builder, @Value("${services.audit-url}") String url) {
        return new AuditClient(InternalHttp.client(builder, url, 1000, 2000), "auth-service");
    }
}
