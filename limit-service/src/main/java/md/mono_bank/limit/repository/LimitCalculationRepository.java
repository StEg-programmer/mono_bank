package md.mono_bank.limit.repository;

import java.util.List;
import java.util.UUID;
import md.mono_bank.limit.entity.LimitCalculation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LimitCalculationRepository extends JpaRepository<LimitCalculation, UUID> {
    List<LimitCalculation> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<LimitCalculation> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);
}
