package md.mono_bank.common;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnnuityTest {
    @Test
    void paymentAndScheduleHaveExactPrincipalAndAdjustedLastInstallment() {
        assertEquals(new BigDecimal("888.49"),
                Annuity.payment(new BigDecimal("10000"), new BigDecimal("12"), 12));
        var rows = Annuity.schedule(new BigDecimal("10000"), new BigDecimal("14"),
                12, LocalDate.of(2026, 1, 31));
        BigDecimal principal = rows.stream().map(Annuity.Installment::principalPart)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, principal.compareTo(new BigDecimal("10000")));
        assertEquals(12, rows.size());
        assertEquals(LocalDate.of(2026, 2, 28), rows.get(0).dueDate());
        assertTrue(rows.stream().allMatch(row ->
                row.total().compareTo(row.principalPart().add(row.interestPart())) == 0));
    }

    @Test
    void zeroInterestAndOneMonthDoNotLoseCents() {
        var rows = Annuity.schedule(new BigDecimal("10000"), BigDecimal.ZERO, 12, LocalDate.now());
        assertEquals(new BigDecimal("833.33"), rows.get(0).total());
        assertEquals(new BigDecimal("833.37"), rows.get(11).total());
        assertEquals(new BigDecimal("10000.00"),
                Annuity.payment(new BigDecimal("10000"), BigDecimal.ZERO, 1));
        assertThrows(IllegalArgumentException.class,
                () -> Annuity.payment(BigDecimal.TEN, BigDecimal.ZERO, 0));
        assertThrows(IllegalArgumentException.class,
                () -> Annuity.schedule(new BigDecimal("0.01"), BigDecimal.ZERO, 600, LocalDate.now()));
    }

    @Test
    void callerRolesAndForeignResourcesAreRejected() {
        UUID customer = UUID.randomUUID();
        assertEquals(customer, Caller.customer(customer, "CUSTOMER"));
        assertEquals(403, assertThrows(ApiException.class, () -> Caller.employee("CUSTOMER")).status());
        assertEquals(403, assertThrows(ApiException.class,
                () -> Caller.customer(customer, "EMPLOYEE")).status());
        assertEquals(404, assertThrows(ApiException.class,
                () -> Caller.owner(customer, UUID.randomUUID())).status());
    }
}
