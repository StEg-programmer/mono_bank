package md.mono_bank.card.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.card.entity.Card;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardRepository extends JpaRepository<Card, UUID> {
    List<Card> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select card from Card card where card.id = :id")
    Optional<Card> findLockedById(@Param("id") UUID id);

    @Query(value = "select nextval('card.virtual_card_numbers')", nativeQuery = true)
    Long nextCardNumber();
}
