package md.mono_bank.account.dto;

import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Одна операция. Поле id — это и есть transactionId. */
public record TransactionResponse(
        UUID id,
        UUID operationId,
        TransactionType type,
        UUID sourceAccountId,
        UUID targetAccountId,
        BigDecimal amount,
        String currency,
        BigDecimal targetAmount,
        String targetCurrency,
        BigDecimal exchangeRate,
        String description,
        Instant createdAt
) {
    public static TransactionResponse from(Transaction t) {
        return new TransactionResponse(t.getId(), t.getOperationId(), t.getType(), t.getSourceAccountId(),
                t.getTargetAccountId(), t.getAmount(), t.getCurrency(), t.getTargetAmount(),
                t.getTargetCurrency(), t.getExchangeRate(), t.getDescription(), t.getCreatedAt());
    }
}
