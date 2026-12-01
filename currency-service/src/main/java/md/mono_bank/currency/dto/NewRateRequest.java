package md.mono_bank.currency.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record NewRateRequest(
        @NotBlank String base,
        @NotBlank String quote,
        @NotNull @Positive @Digits(integer = 11, fraction = 8) BigDecimal rate
) {
}
