package md.mono_bank.document.client;

import java.time.LocalDate;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.document.dto.AccountInfoResponse;
import md.mono_bank.document.dto.AccountStatementResponse;
import md.mono_bank.document.dto.StatementEntryResponse;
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

    public AccountInfoResponse get(UUID accountId) {
        AccountInfoResponse response = transport.get(baseUrl, "/internal/accounts/" + accountId,
                AccountInfoResponse.class);
        if (response.customerId() == null || response.accountNumber() == null || response.accountNumber().isBlank()
                || response.currency() == null || response.currency().isBlank()) {
            throw ApiException.unavailable();
        }
        return response;
    }

    public AccountStatementResponse statement(UUID accountId, LocalDate from, LocalDate to) {
        AccountStatementResponse response = transport.get(baseUrl,
                "/internal/accounts/" + accountId + "/statement?from=" + from + "&to=" + to,
                AccountStatementResponse.class);
        if (response.openingBalance() == null || response.closingBalance() == null || response.transactions() == null) {
            throw ApiException.unavailable();
        }
        for (StatementEntryResponse entry : response.transactions()) {
            if (entry == null || entry.createdAt() == null || entry.type() == null || entry.type().isBlank()
                    || entry.amount() == null || entry.currency() == null || entry.currency().isBlank()) {
                throw ApiException.unavailable();
            }
        }
        return response;
    }
}
