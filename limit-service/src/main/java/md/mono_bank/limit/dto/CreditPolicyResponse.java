package md.mono_bank.limit.dto;

import java.math.BigDecimal;
import md.mono_bank.limit.entity.CreditPolicy;

public record CreditPolicyResponse(
        int minAge,
        int maxAge,
        BigDecimal minIncome,
        BigDecimal incomeMultiplier,
        BigDecimal maxAmount,
        BigDecimal maxPaymentShare) {
    public static CreditPolicyResponse from(CreditPolicy entity) {
        return new CreditPolicyResponse(
                entity.getMinAge(),
                entity.getMaxAge(),
                entity.getMinIncome(),
                entity.getIncomeMultiplier(),
                entity.getMaxAmount(),
                entity.getMaxPaymentShare());
    }
}
