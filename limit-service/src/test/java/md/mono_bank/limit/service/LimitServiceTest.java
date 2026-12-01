package md.mono_bank.limit.service;

import java.math.BigDecimal;
import java.util.UUID;
import md.mono_bank.limit.dto.CreditCheckRequest;
import md.mono_bank.limit.dto.CreditDecisionResponse;
import md.mono_bank.limit.dto.CreditPolicyResponse;
import md.mono_bank.limit.entity.EmploymentStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LimitServiceTest {
    private final CreditPolicyResponse policy = new CreditPolicyResponse(18, 65,
            new BigDecimal("3000"), BigDecimal.TEN, new BigDecimal("200000"), new BigDecimal("0.40"));
    private final CreditCheckRequest request = new CreditCheckRequest(UUID.randomUUID(),
            new BigDecimal("10000"), 12, new BigDecimal("14"));

    @Test
    void ageBoundariesAndIncomeRefusals() {
        assertThat(CreditEligibility.calculate(policy, request, new BigDecimal("6000"), 18, EmploymentStatus.EMPLOYED).allowed()).isTrue();
        assertThat(CreditEligibility.calculate(policy, request, new BigDecimal("6000"), 65, EmploymentStatus.EMPLOYED).allowed()).isTrue();
        assertThat(CreditEligibility.calculate(policy, request, new BigDecimal("6000"), 17, EmploymentStatus.EMPLOYED).reasons()).contains("AGE_OUT_OF_RANGE");
        assertThat(CreditEligibility.calculate(policy, request, new BigDecimal("6000"), 66, EmploymentStatus.EMPLOYED).reasons()).contains("AGE_OUT_OF_RANGE");
        assertThat(CreditEligibility.calculate(policy, request, BigDecimal.ZERO, 30, EmploymentStatus.UNEMPLOYED).reasons())
                .contains("INCOME_TOO_LOW", "UNEMPLOYED", "PAYMENT_TOO_HIGH");
    }

    @Test
    void amountCeilingAndPaymentShareAreBothEnforced() {
        var largeRequest = new CreditCheckRequest(UUID.randomUUID(), new BigDecimal("40000"), 1, BigDecimal.ZERO);
        CreditDecisionResponse result = CreditEligibility.calculate(policy, largeRequest,
                new BigDecimal("3000"), 30, EmploymentStatus.EMPLOYED);
        assertThat(result.maxAmount()).isEqualByComparingTo("30000");
        assertThat(result.reasons()).containsExactly("CREDIT_LIMIT_EXCEEDED", "PAYMENT_TOO_HIGH");
    }
}
