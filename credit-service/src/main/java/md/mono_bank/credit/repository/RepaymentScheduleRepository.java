package md.mono_bank.credit.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.credit.entity.RepaymentSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepaymentScheduleRepository extends JpaRepository<RepaymentSchedule, UUID> {
    List<RepaymentSchedule> findByLoanIdOrderByNumberAsc(UUID loanId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RepaymentSchedule> findFirstByLoanIdAndPaidFalseOrderByNumberAsc(UUID loanId);

    @Query("select coalesce(sum(row.total), 0) from RepaymentSchedule row where row.loan.id = :loanId and row.paid = false")
    BigDecimal remainingDebt(@Param("loanId") UUID loanId);
}
