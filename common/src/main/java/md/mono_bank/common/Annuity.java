package md.mono_bank.common;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class Annuity {
    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);

    private Annuity() {
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    public static BigDecimal payment(BigDecimal principal, BigDecimal annualRate, int months) {
        if (principal.signum() <= 0 || annualRate.signum() < 0 || months < 1 || months > 600) {
            throw new IllegalArgumentException("Invalid loan parameters");
        }
        BigDecimal monthlyRate = annualRate.divide(new BigDecimal("1200"), MC);
        if (monthlyRate.signum() == 0) {
            return money(principal.divide(BigDecimal.valueOf(months), MC));
        }
        BigDecimal power = BigDecimal.ONE.add(monthlyRate).pow(months, MC);
        return money(principal.multiply(monthlyRate, MC).multiply(power, MC)
                .divide(power.subtract(BigDecimal.ONE), MC));
    }

    public record Installment(int number, LocalDate dueDate, BigDecimal principalPart,
            BigDecimal interestPart, BigDecimal total) {
    }

    public static List<Installment> schedule(BigDecimal principal, BigDecimal annualRate,
            int months, LocalDate started) {
        BigDecimal monthlyPayment = payment(principal, annualRate, months);
        BigDecimal balance = money(principal);
        BigDecimal monthlyRate = annualRate.divide(new BigDecimal("1200"), MC);
        List<Installment> rows = new ArrayList<>();
        for (int number = 1; number <= months; number++) {
            BigDecimal interest = money(balance.multiply(monthlyRate, MC));
            BigDecimal principalPart = number == months ? balance : monthlyPayment.subtract(interest).min(balance);
            BigDecimal total = principalPart.add(interest);
            if (principalPart.signum() < 0 || total.signum() <= 0) {
                throw new IllegalArgumentException("Schedule contains an unpayable installment");
            }
            rows.add(new Installment(number, started.plusMonths(number), principalPart, interest, total));
            balance = balance.subtract(principalPart);
        }
        return List.copyOf(rows);
    }
}
