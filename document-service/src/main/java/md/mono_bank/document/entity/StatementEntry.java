package md.mono_bank.document.entity;

import java.math.BigDecimal;
import java.time.Instant;

public record StatementEntry(
        Instant createdAt,
        String type,
        BigDecimal amount,
        String currency,
        String description) {
}
