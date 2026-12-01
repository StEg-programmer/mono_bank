package md.mono_bank.limit.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreditPolicyRequest(
        @Min(0) @Max(120) int minAge,
        @Min(1) @Max(120) int maxAge,
        @NotNull @DecimalMin("0") @Digits(integer = 17, fraction = 2) BigDecimal minIncome,
        @NotNull @DecimalMin("0.01") @DecimalMax("1000") @Digits(integer = 8, fraction = 2) BigDecimal incomeMultiplier,
        @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal maxAmount,
        @NotNull @DecimalMin("0.0001") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal maxPaymentShare) {
}
