package md.mono_bank.limit.client;

import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.limit.dto.CustomerFinancialProfile;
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

    public CustomerFinancialProfile getFinancialProfile(UUID customerId) {
        CustomerFinancialProfile response = transport.get(baseUrl, "/internal/customers/" + customerId,
                CustomerFinancialProfile.class);
        if (response.birthDate() == null || response.monthlyIncome() == null || response.employmentStatus() == null) {
            throw ApiException.unavailable();
        }
        return response;
    }
}
