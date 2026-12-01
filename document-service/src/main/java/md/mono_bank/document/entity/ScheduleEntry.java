package md.mono_bank.document.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ScheduleEntry(
        int number,
        LocalDate dueDate,
        BigDecimal principalPart,
        BigDecimal interestPart,
        BigDecimal total,
        boolean paid) {
}
