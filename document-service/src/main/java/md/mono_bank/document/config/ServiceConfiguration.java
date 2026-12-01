package md.mono_bank.document.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.ZoneId;
import md.mono_bank.common.Events;
import md.mono_bank.common.RemoteApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ServiceConfiguration {
    @Bean
    public RemoteApi remoteApi(ObjectMapper mapper) {
        return new RemoteApi(mapper);
    }

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Europe/Chisinau"));
    }

    @Bean
    public Events events(ObjectMapper mapper,
            @Value("${services.notification-url:http://localhost:8090}") String notificationUrl,
            @Value("${services.audit-url:http://localhost:8091}") String auditUrl,
            @Value("${spring.application.name}") String serviceName) {
        return new Events(new RemoteApi(mapper, 2000), notificationUrl, auditUrl, serviceName);
    }

}
