package md.mono_bank.account.dto;

import jakarta.validation.constraints.NotBlank;

public record OpenAccountRequest(@NotBlank String currency) {
}
