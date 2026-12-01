package md.mono_bank.customer.dto;

import jakarta.validation.constraints.NotNull;
import md.mono_bank.customer.entity.CustomerStatus;

public record ChangeStatusRequest(@NotNull CustomerStatus status) {
}
