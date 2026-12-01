package md.mono_bank.card.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record IssueCardRequest(
        @NotNull UUID accountId) {
}
