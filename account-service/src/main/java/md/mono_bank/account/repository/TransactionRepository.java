package md.mono_bank.account.repository;

import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByOperationId(UUID operationId);

    /** Сколько ушло со счёта операциями указанных типов с момента since (для суточного лимита). */
    @Query("""
            select coalesce(sum(t.amount), 0) from Transaction t
            where t.sourceAccountId = :accountId and t.type in :types and t.createdAt >= :since
            """)
    BigDecimal sumOutgoingSince(@Param("accountId") UUID accountId,
                                @Param("types") Collection<TransactionType> types,
                                @Param("since") Instant since);

    /** Всё, что ушло со счёта с момента since (для выписки). */
    @Query("""
            select coalesce(sum(t.amount), 0) from Transaction t
            where t.sourceAccountId = :accountId and t.createdAt >= :since
            """)
    BigDecimal sumAllOutgoingSince(@Param("accountId") UUID accountId, @Param("since") Instant since);

    /** Всё, что пришло на счёт с момента since (для выписки). */
    @Query("""
            select coalesce(sum(t.targetAmount), 0) from Transaction t
            where t.targetAccountId = :accountId and t.createdAt >= :since
            """)
    BigDecimal sumAllIncomingSince(@Param("accountId") UUID accountId, @Param("since") Instant since);

    /** Операции по счёту за период [from, to), старые сверху. */
    @Query("""
            select t from Transaction t
            where (t.sourceAccountId = :accountId or t.targetAccountId = :accountId)
              and t.createdAt >= :from and t.createdAt < :to
            order by t.createdAt asc, t.id asc
            """)
    List<Transaction> findByAccountAndPeriod(@Param("accountId") UUID accountId,
                                             @Param("from") Instant from,
                                             @Param("to") Instant to);
}
