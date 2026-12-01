package md.mono_bank.validation.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record TransferAdmissionRequest(
        @NotNull UUID customerId) {
}
