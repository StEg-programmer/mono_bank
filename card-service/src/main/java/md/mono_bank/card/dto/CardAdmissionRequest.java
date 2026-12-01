package md.mono_bank.card.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CardAdmissionRequest(
        UUID customerId,
        String cardStatus,
        LocalDate cardExpiresOn,
        String accountStatus,
        String currency,
        BigDecimal amount) {
}
