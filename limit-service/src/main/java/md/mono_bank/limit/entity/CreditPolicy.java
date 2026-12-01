package md.mono_bank.limit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "credit_policy", schema = "limits")
@Getter
@Setter
@NoArgsConstructor
public class CreditPolicy {
    @Id
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "min_age", nullable = false)
    private int minAge;

    @Column(name = "max_age", nullable = false)
    private int maxAge;

    @Column(name = "min_income", nullable = false, precision = 19, scale = 2)
    private BigDecimal minIncome;

    @Column(name = "income_multiplier", nullable = false, precision = 10, scale = 2)
    private BigDecimal incomeMultiplier;

    @Column(name = "max_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "max_payment_share", nullable = false, precision = 6, scale = 4)
    private BigDecimal maxPaymentShare;
}
