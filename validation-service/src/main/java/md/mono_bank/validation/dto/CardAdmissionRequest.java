package md.mono_bank.validation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CardAdmissionRequest(
        @NotNull UUID customerId,
        @NotBlank String cardStatus,
        @NotNull LocalDate cardExpiresOn,
        @NotBlank String accountStatus,
        @NotBlank String currency,
        @NotNull BigDecimal amount) {
}
