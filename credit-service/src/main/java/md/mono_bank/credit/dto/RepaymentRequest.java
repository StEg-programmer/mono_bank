package md.mono_bank.credit.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record RepaymentRequest(
        @NotNull UUID sourceAccountId) {
}
