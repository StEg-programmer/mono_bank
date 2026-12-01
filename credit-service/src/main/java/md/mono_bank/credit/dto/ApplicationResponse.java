package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import md.mono_bank.credit.entity.ApplicationStatus;
import md.mono_bank.credit.entity.CreditApplication;

public record ApplicationResponse(
        UUID id,
        UUID customerId,
        UUID productId,
        UUID accountId,
        BigDecimal amount,
        int termMonths,
        BigDecimal annualRate,
        String productName,
        ApplicationStatus status,
        String rejectionReason,
        Integer errorStatus,
        String errorMessage,
        UUID disbursementOperationId,
        Instant createdAt) {
    public static ApplicationResponse from(CreditApplication entity) {
        return new ApplicationResponse(
                entity.getId(),
                entity.getCustomerId(),
                entity.getProduct().getId(),
                entity.getAccountId(),
                entity.getAmount(),
                entity.getTermMonths(),
                entity.getAnnualRate(),
                entity.getProductName(),
                entity.getStatus(),
                entity.getRejectionReason(),
                entity.getErrorStatus(),
                entity.getErrorMessage(),
                entity.getDisbursementOperationId(),
                entity.getCreatedAt());
    }
}
