package md.mono_bank.credit.client;

import java.util.Set;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.common.dto.AccountOperationRequest;
import md.mono_bank.common.dto.AccountOperationResponse;
import md.mono_bank.credit.dto.AccountInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AccountClient {
    private final RemoteApi transport;
    private final String baseUrl;

    public AccountClient(RemoteApi transport, @Value("${services.account-url}") String baseUrl) {
        this.transport = transport;
        this.baseUrl = baseUrl;
    }

    public AccountInfo get(UUID accountId) {
        AccountInfo response = transport.get(baseUrl, "/internal/accounts/" + accountId, AccountInfo.class);
        if (response.customerId() == null || response.currency() == null || response.status() == null
                || !Set.of("MDL", "EUR", "USD").contains(response.currency())
                || !Set.of("ACTIVE", "BLOCKED", "CLOSED").contains(response.status())) {
            throw ApiException.unavailable();
        }
        return response;
    }

    public UUID execute(AccountOperationRequest request) {
        try {
            AccountOperationResponse response = transport.post(baseUrl, "/internal/accounts/operations",
                    request, AccountOperationResponse.class);
            if (response.id() == null && response.transactionId() == null) {
                throw ApiException.unknown();
            }
            if (response.id() != null && response.transactionId() != null
                    && !response.id().equals(response.transactionId())) {
                throw ApiException.unknown();
            }
            return response.id() != null ? response.id() : response.transactionId();
        } catch (ApiException exception) {
            if (exception.status() >= 500) {
                throw ApiException.unknown();
            }
            throw exception;
        }
    }
}
