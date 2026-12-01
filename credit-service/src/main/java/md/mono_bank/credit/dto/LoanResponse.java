package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import md.mono_bank.credit.entity.Loan;
import md.mono_bank.credit.entity.LoanStatus;

public record LoanResponse(
        UUID id,
        UUID applicationId,
        UUID customerId,
        UUID accountId,
        BigDecimal principal,
        BigDecimal annualRate,
        int termMonths,
        BigDecimal monthlyPayment,
        BigDecimal remainingDebt,
        LoanStatus status,
        UUID disbursementTransactionId,
        Instant startedAt) {
    public static LoanResponse from(Loan entity) {
        return new LoanResponse(
                entity.getId(),
                entity.getApplication().getId(),
                entity.getCustomerId(),
                entity.getAccountId(),
                entity.getPrincipal(),
                entity.getAnnualRate(),
                entity.getTermMonths(),
                entity.getMonthlyPayment(),
                entity.getRemainingDebt(),
                entity.getStatus(),
                entity.getDisbursementTransactionId(),
                entity.getStartedAt());
    }
}
