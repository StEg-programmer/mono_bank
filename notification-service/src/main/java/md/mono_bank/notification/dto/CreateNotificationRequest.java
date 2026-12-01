package md.mono_bank.notification.dto;

import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import md.mono_bank.notification.entity.NotificationType;

public record CreateNotificationRequest(
        @NotNull UUID customerId,
        @NotNull NotificationType type,
        @NotBlank @Size(max = 200) @Pattern(regexp = "[^\\r\\n]*") String title,
        @NotBlank @Size(max = 10000) String text) {
}
