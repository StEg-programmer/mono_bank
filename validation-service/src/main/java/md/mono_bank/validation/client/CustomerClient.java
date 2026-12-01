package md.mono_bank.validation.client;

import java.util.Set;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.validation.dto.CustomerCreditProfile;
import md.mono_bank.validation.dto.CustomerStatusResponse;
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

    public CustomerStatusResponse getStatus(UUID customerId) {
        CustomerStatusResponse response = transport.get(baseUrl, "/internal/customers/" + customerId,
                CustomerStatusResponse.class);
        validateStatus(response.status());
        return response;
    }

    public CustomerCreditProfile getCreditProfile(UUID customerId) {
        CustomerCreditProfile response = transport.get(baseUrl, "/internal/customers/" + customerId,
                CustomerCreditProfile.class);
        validateStatus(response.status());
        if (response.verificationStatus() == null
                || !Set.of("VERIFIED", "UNVERIFIED").contains(response.verificationStatus())) {
            throw ApiException.unavailable();
        }
        return response;
    }

    private void validateStatus(String status) {
        if (status == null || !Set.of("ACTIVE", "BLOCKED").contains(status)) {
            throw ApiException.unavailable();
        }
    }
}
