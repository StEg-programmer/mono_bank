package md.mono_bank.limit.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import md.mono_bank.common.Annuity;
import md.mono_bank.limit.dto.CreditCheckRequest;
import md.mono_bank.limit.dto.CreditDecisionResponse;
import md.mono_bank.limit.dto.CreditPolicyResponse;
import md.mono_bank.limit.entity.EmploymentStatus;

public final class CreditEligibility {
    private CreditEligibility() {
    }

    public static CreditDecisionResponse calculate(CreditPolicyResponse policy, CreditCheckRequest request,
            BigDecimal income, int age, EmploymentStatus employment) {
        BigDecimal maximum = Annuity.money(income.multiply(policy.incomeMultiplier())
                .min(policy.maxAmount()).max(BigDecimal.ZERO));
        BigDecimal payment = Annuity.payment(request.amount(), request.annualRate(), request.termMonths());
        List<String> reasons = new ArrayList<>();
        if (age < policy.minAge() || age > policy.maxAge()) {
            reasons.add("AGE_OUT_OF_RANGE");
        }
        if (income.compareTo(policy.minIncome()) < 0) {
            reasons.add("INCOME_TOO_LOW");
        }
        if (employment == EmploymentStatus.UNEMPLOYED) {
            reasons.add("UNEMPLOYED");
        }
        if (request.amount().compareTo(maximum) > 0) {
            reasons.add("CREDIT_LIMIT_EXCEEDED");
        }
        if (payment.compareTo(income.multiply(policy.maxPaymentShare())) > 0) {
            reasons.add("PAYMENT_TOO_HIGH");
        }
        return new CreditDecisionResponse(reasons.isEmpty(), maximum, payment, List.copyOf(reasons));
    }
}
