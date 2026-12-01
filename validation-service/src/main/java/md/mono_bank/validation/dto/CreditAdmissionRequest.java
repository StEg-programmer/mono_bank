package md.mono_bank.validation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record CreditAdmissionRequest(
        @NotNull UUID customerId,
        @NotBlank String accountCurrency,
        @NotNull Boolean accountOwnedByCustomer,
        @NotNull Boolean limitAllowed,
        @NotNull List<@NotBlank String> limitReasons) {
}
