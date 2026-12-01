package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LoanDetailsResponse(
        UUID id,
        UUID customerId,
        UUID accountId,
        String productName,
        BigDecimal principal,
        BigDecimal annualRate,
        int termMonths,
        BigDecimal monthlyPayment,
        BigDecimal remainingDebt,
        String status,
        Instant startedAt,
        List<ScheduleResponse> schedule) {
}
