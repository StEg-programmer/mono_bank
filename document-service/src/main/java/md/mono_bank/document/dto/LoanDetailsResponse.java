package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LoanDetailsResponse(
        UUID customerId,
        String productName,
        BigDecimal principal,
        BigDecimal annualRate,
        Integer termMonths,
        BigDecimal monthlyPayment,
        Instant startedAt,
        List<ScheduleEntryResponse> schedule) {
}
