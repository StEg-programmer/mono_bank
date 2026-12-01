package md.mono_bank.card.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.card.entity.CardPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardPaymentRepository extends JpaRepository<CardPayment, UUID> {
    Optional<CardPayment> findByOperationId(UUID operationId);

    List<CardPayment> findByCardIdAndCustomerIdOrderByCreatedAtDesc(UUID cardId, UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from CardPayment payment where payment.operationId = :operationId")
    Optional<CardPayment> findLockedByOperationId(@Param("operationId") UUID operationId);
}
