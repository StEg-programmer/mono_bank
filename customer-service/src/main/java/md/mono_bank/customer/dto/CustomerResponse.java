package md.mono_bank.customer.dto;

import md.mono_bank.customer.entity.Customer;
import md.mono_bank.customer.entity.CustomerStatus;
import md.mono_bank.customer.entity.EmploymentStatus;
import md.mono_bank.customer.entity.VerificationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Что Customer отдаёт наружу и другим сервисам (Validation, Limit, Document, Notification). */
public record CustomerResponse(
        UUID id,
        UUID userId,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate birthDate,
        BigDecimal monthlyIncome,
        EmploymentStatus employmentStatus,
        CustomerStatus status,
        VerificationStatus verificationStatus,
        Instant createdAt
) {
    public static CustomerResponse from(Customer c) {
        return new CustomerResponse(c.getId(), c.getUserId(), c.getFirstName(), c.getLastName(),
                c.getEmail(), c.getPhone(), c.getBirthDate(), c.getMonthlyIncome(),
                c.getEmploymentStatus(), c.getStatus(), c.getVerificationStatus(), c.getCreatedAt());
    }
}
