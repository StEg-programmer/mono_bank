package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ScheduleEntryResponse(
        int number,
        LocalDate dueDate,
        BigDecimal principalPart,
        BigDecimal interestPart,
        BigDecimal total,
        boolean paid) {
}
