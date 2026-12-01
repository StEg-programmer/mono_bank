package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record LimitCheckRequest(
        UUID customerId,
        BigDecimal amount,
        int termMonths,
        BigDecimal annualRate) {
}
