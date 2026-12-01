package md.mono_bank.document.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record LoanSnapshot(
        String productName,
        BigDecimal principal,
        BigDecimal annualRate,
        int termMonths,
        BigDecimal monthlyPayment,
        Instant startedAt,
        List<ScheduleEntry> schedule) {
}
