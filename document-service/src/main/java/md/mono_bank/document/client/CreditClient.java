package md.mono_bank.document.client;

import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.RemoteApi;
import md.mono_bank.document.dto.LoanDetailsResponse;
import md.mono_bank.document.dto.ScheduleEntryResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CreditClient {
    private final RemoteApi transport;
    private final String baseUrl;

    public CreditClient(RemoteApi transport, @Value("${services.credit-url}") String baseUrl) {
        this.transport = transport;
        this.baseUrl = baseUrl;
    }

    public LoanDetailsResponse details(UUID loanId) {
        LoanDetailsResponse response = transport.get(baseUrl, "/internal/credits/loans/" + loanId,
                LoanDetailsResponse.class);
        if (response.customerId() == null || response.productName() == null || response.productName().isBlank()
                || response.principal() == null || response.annualRate() == null || response.termMonths() == null
                || response.termMonths() < 1 || response.monthlyPayment() == null
                || response.startedAt() == null || response.schedule() == null) {
            throw ApiException.unavailable();
        }
        for (ScheduleEntryResponse row : response.schedule()) {
            if (row == null || row.number() < 1 || row.dueDate() == null || row.principalPart() == null
                    || row.interestPart() == null || row.total() == null) {
                throw ApiException.unavailable();
            }
        }
        return response;
    }
}
