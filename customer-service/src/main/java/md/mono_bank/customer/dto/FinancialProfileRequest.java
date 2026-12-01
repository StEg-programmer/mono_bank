package md.mono_bank.customer.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import md.mono_bank.customer.entity.EmploymentStatus;

import java.math.BigDecimal;

/** Сотрудник указывает доход и занятость клиента. */
public record FinancialProfileRequest(
        @NotNull @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal monthlyIncome,
        @NotNull EmploymentStatus employmentStatus
) {
}
