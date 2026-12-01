package md.mono_bank.credit.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.credit.entity.ApplicationStatus;
import md.mono_bank.credit.entity.CreditApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditApplicationRepository extends JpaRepository<CreditApplication, UUID> {
    List<CreditApplication> findAllByOrderByCreatedAtDesc();

    List<CreditApplication> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    boolean existsByCustomerIdAndStatusIn(UUID customerId, Collection<ApplicationStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select application from CreditApplication application where application.id = :id")
    Optional<CreditApplication> findLockedById(@Param("id") UUID id);

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtextextended(cast(:customerId as text), 0))",
            nativeQuery = true)
    Integer lockCustomer(@Param("customerId") UUID customerId);
}
