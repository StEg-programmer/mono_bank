package md.mono_bank.card.client;

import java.util.UUID;
import md.mono_bank.card.dto.CustomerName;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CustomerClient {
    private final RemoteApi transport;
    private final String baseUrl;

    public CustomerClient(RemoteApi transport, @Value("${services.customer-url}") String baseUrl) {
        this.transport = transport;
        this.baseUrl = baseUrl;
    }

    public CustomerName getName(UUID customerId) {
        CustomerName response = transport.get(baseUrl, "/internal/customers/" + customerId, CustomerName.class);
        if (response.firstName() == null || response.firstName().isBlank()
                || response.lastName() == null || response.lastName().isBlank()) {
            throw ApiException.unavailable();
        }
        return response;
    }
}
