package md.mono_bank.credit.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.credit.entity.Repayment;
import md.mono_bank.credit.entity.RepaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepaymentRepository extends JpaRepository<Repayment, UUID> {
    Optional<Repayment> findByOperationId(UUID operationId);

    boolean existsByLoanIdAndStatus(UUID loanId, RepaymentStatus status);

    List<Repayment> findByLoanIdOrderByCreatedAtDesc(UUID loanId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select repayment from Repayment repayment where repayment.operationId = :operationId")
    Optional<Repayment> findLockedByOperationId(@Param("operationId") UUID operationId);
}
