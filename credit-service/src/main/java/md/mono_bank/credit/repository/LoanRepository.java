package md.mono_bank.credit.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.credit.entity.Loan;
import md.mono_bank.credit.entity.LoanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanRepository extends JpaRepository<Loan, UUID> {
    boolean existsByCustomerIdAndStatus(UUID customerId, LoanStatus status);

    Optional<Loan> findByApplicationId(UUID applicationId);

    List<Loan> findByCustomerIdOrderByStartedAtDesc(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select loan from Loan loan where loan.id = :id")
    Optional<Loan> findLockedById(@Param("id") UUID id);
}
