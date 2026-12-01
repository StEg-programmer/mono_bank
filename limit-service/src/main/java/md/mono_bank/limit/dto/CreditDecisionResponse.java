package md.mono_bank.limit.dto;

import java.math.BigDecimal;
import java.util.List;

public record CreditDecisionResponse(
        boolean allowed,
        BigDecimal maxAmount,
        BigDecimal monthlyPayment,
        List<String> reasons) {
}
