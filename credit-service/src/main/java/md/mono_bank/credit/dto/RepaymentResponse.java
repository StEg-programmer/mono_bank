package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import md.mono_bank.credit.entity.Repayment;
import md.mono_bank.credit.entity.RepaymentStatus;

public record RepaymentResponse(
        UUID id,
        UUID loanId,
        UUID scheduleId,
        UUID customerId,
        UUID operationId,
        UUID sourceAccountId,
        BigDecimal amount,
        RepaymentStatus status,
        UUID transactionId,
        Integer errorStatus,
        String rejectReason,
        String errorMessage,
        Instant createdAt) {
    public static RepaymentResponse from(Repayment entity) {
        return new RepaymentResponse(
                entity.getId(),
                entity.getLoan().getId(),
                entity.getSchedule().getId(),
                entity.getCustomerId(),
                entity.getOperationId(),
                entity.getSourceAccountId(),
                entity.getAmount(),
                entity.getStatus(),
                entity.getTransactionId(),
                entity.getErrorStatus(),
                entity.getRejectReason(),
                entity.getErrorMessage(),
                entity.getCreatedAt());
    }
}
