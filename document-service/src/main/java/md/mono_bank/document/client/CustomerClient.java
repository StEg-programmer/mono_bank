package md.mono_bank.document.client;

import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.document.dto.CustomerNameResponse;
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

    public CustomerNameResponse getName(UUID customerId) {
        CustomerNameResponse response = transport.get(baseUrl, "/internal/customers/" + customerId,
                CustomerNameResponse.class);
        if (response.firstName() == null || response.firstName().isBlank()
                || response.lastName() == null || response.lastName().isBlank()) {
            throw ApiException.unavailable();
        }
        return response;
    }
}
