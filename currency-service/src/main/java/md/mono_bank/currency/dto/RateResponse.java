package md.mono_bank.currency.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** rate — сколько единиц quote за 1 base. */
public record RateResponse(String base, String quote, BigDecimal rate, Instant updatedAt) {
}
