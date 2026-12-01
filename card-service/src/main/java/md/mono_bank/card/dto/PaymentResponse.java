package md.mono_bank.card.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import md.mono_bank.card.entity.CardPayment;
import md.mono_bank.card.entity.PaymentStatus;

public record PaymentResponse(
        UUID id,
        UUID operationId,
        UUID customerId,
        UUID cardId,
        UUID accountId,
        BigDecimal amount,
        String currency,
        String merchant,
        PaymentStatus status,
        UUID transactionId,
        Integer errorStatus,
        String rejectReason,
        String errorMessage,
        Instant createdAt) {
    public static PaymentResponse from(CardPayment entity) {
        return new PaymentResponse(
                entity.getId(),
                entity.getOperationId(),
                entity.getCustomerId(),
                entity.getCard().getId(),
                entity.getAccountId(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getMerchant(),
                entity.getStatus(),
                entity.getTransactionId(),
                entity.getErrorStatus(),
                entity.getRejectReason(),
                entity.getErrorMessage(),
                entity.getCreatedAt());
    }
}
