package md.mono_bank.account.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Запись журнала операций. После сохранения не меняется. */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    private UUID id;

    @Column(name = "operation_id", nullable = false, unique = true)
    private UUID operationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransactionType type;

    @Column(name = "initiator_customer_id")
    private UUID initiatorCustomerId;

    @Column(name = "source_account_id", nullable = false)
    private UUID sourceAccountId;

    @Column(name = "target_account_id", nullable = false)
    private UUID targetAccountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "target_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "target_currency", nullable = false, length = 3)
    private String targetCurrency;

    @Column(name = "exchange_rate", precision = 19, scale = 8)
    private BigDecimal exchangeRate;

    @Column(length = 255)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(UUID operationId, TransactionType type, UUID initiatorCustomerId,
                       Account source, Account target, BigDecimal amount, BigDecimal targetAmount,
                       BigDecimal exchangeRate, String description) {
        this.id = UUID.randomUUID();
        this.operationId = operationId;
        this.type = type;
        this.initiatorCustomerId = initiatorCustomerId;
        this.sourceAccountId = source.getId();
        this.targetAccountId = target.getId();
        this.amount = amount;
        this.currency = source.getCurrency();
        this.targetAmount = targetAmount;
        this.targetCurrency = target.getCurrency();
        this.exchangeRate = exchangeRate;
        this.description = description;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOperationId() { return operationId; }
    public TransactionType getType() { return type; }
    public UUID getInitiatorCustomerId() { return initiatorCustomerId; }
    public UUID getSourceAccountId() { return sourceAccountId; }
    public UUID getTargetAccountId() { return targetAccountId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public BigDecimal getTargetAmount() { return targetAmount; }
    public String getTargetCurrency() { return targetCurrency; }
    public BigDecimal getExchangeRate() { return exchangeRate; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
