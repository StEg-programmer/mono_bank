package md.mono_bank.validation.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.ZoneId;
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

}
