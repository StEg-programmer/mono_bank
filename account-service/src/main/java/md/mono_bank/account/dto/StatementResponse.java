package md.mono_bank.account.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Выписка для Document: остаток на начало и конец периода плюс операции. */
public record StatementResponse(
        UUID accountId,
        UUID customerId,
        String accountNumber,
        String currency,
        LocalDate from,
        LocalDate to,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        List<TransactionResponse> transactions
) {
}
