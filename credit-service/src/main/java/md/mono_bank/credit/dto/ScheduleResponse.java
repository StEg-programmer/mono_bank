package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import md.mono_bank.credit.entity.RepaymentSchedule;

public record ScheduleResponse(
        UUID id,
        UUID loanId,
        int number,
        LocalDate dueDate,
        BigDecimal principalPart,
        BigDecimal interestPart,
        BigDecimal total,
        boolean paid) {
    public static ScheduleResponse from(RepaymentSchedule entity) {
        return new ScheduleResponse(
                entity.getId(),
                entity.getLoan().getId(),
                entity.getNumber(),
                entity.getDueDate(),
                entity.getPrincipalPart(),
                entity.getInterestPart(),
                entity.getTotal(),
                entity.isPaid());
    }
}
