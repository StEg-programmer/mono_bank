package md.mono_bank.limit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import md.mono_bank.limit.entity.EmploymentStatus;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerFinancialProfile(
        LocalDate birthDate,
        BigDecimal monthlyIncome,
        EmploymentStatus employmentStatus) {
}
