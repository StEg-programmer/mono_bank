package md.mono_bank.credit.client;

import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.credit.dto.LimitCheckRequest;
import md.mono_bank.credit.dto.LimitCheckResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LimitClient {
    private final RemoteApi transport;
    private final String baseUrl;

    public LimitClient(RemoteApi transport, @Value("${services.limit-url}") String baseUrl) {
        this.transport = transport;
        this.baseUrl = baseUrl;
    }

    public LimitCheckResponse check(LimitCheckRequest request) {
        LimitCheckResponse response = transport.post(baseUrl, "/internal/limits/credit-check",
                request, LimitCheckResponse.class);
        if (response.allowed() == null || response.reasons() == null || response.maxAmount() == null
                || response.monthlyPayment() == null
                || response.reasons().stream().anyMatch(reason -> reason == null || reason.isBlank())) {
            throw ApiException.unavailable();
        }
        return response;
    }
}
