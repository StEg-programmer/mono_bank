package md.mono_bank.limit.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import md.mono_bank.limit.entity.EmploymentStatus;
import md.mono_bank.limit.entity.LimitCalculation;

public record CalculationResponse(
        UUID id,
        UUID customerId,
        BigDecimal amount,
        int termMonths,
        BigDecimal annualRate,
        BigDecimal monthlyIncome,
        int age,
        EmploymentStatus employmentStatus,
        BigDecimal maxAmount,
        BigDecimal monthlyPayment,
        boolean allowed,
        List<String> reasons,
        Instant createdAt) {
    public static CalculationResponse from(LimitCalculation entity) {
        return new CalculationResponse(
                entity.getId(),
                entity.getCustomerId(),
                entity.getAmount(),
                entity.getTermMonths(),
                entity.getAnnualRate(),
                entity.getMonthlyIncome(),
                entity.getAge(),
                entity.getEmploymentStatus(),
                entity.getMaxAmount(),
                entity.getMonthlyPayment(),
                entity.isAllowed(),
                entity.getReasons().isEmpty() ? List.of() : List.of(entity.getReasons().split(",")),
                entity.getCreatedAt());
    }
}
