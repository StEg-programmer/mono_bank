package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StatementEntryResponse(
        Instant createdAt,
        String type,
        BigDecimal amount,
        String currency,
        String description) {
}
