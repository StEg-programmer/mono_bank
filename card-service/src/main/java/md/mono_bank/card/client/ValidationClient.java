package md.mono_bank.card.client;

import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.card.dto.AdmissionResponse;
import md.mono_bank.card.dto.CardAdmissionRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ValidationClient {
    private final RemoteApi transport;
    private final String baseUrl;

    public ValidationClient(RemoteApi transport, @Value("${services.validation-url}") String baseUrl) {
        this.transport = transport;
        this.baseUrl = baseUrl;
    }

    public void requireAllowed(CardAdmissionRequest request) {
        AdmissionResponse response = transport.post(baseUrl, "/internal/validation/card-payment",
                request, AdmissionResponse.class);
        if (response.allowed() == null || response.reasons() == null
                || response.reasons().stream().anyMatch(reason -> reason == null || reason.isBlank())) {
            throw ApiException.unavailable();
        }
        if (!response.allowed()) {
            String reason = response.reasons().isEmpty() ? "OPERATION_NOT_ALLOWED" : response.reasons().get(0);
            throw ApiException.rule(reason);
        }
    }
}
