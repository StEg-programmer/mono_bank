package md.mono_bank.account.repository;

import jakarta.persistence.LockModeType;
import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * SELECT ... FOR UPDATE: пока наша транзакция не закончится,
     * никто другой не сможет изменить этот счёт — второй перевод подождёт.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    List<Account> findByCustomerIdAndTypeOrderByCreatedAt(UUID customerId, AccountType type);

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);
}
