package md.mono_bank.card.service;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import md.mono_bank.card.dto.PaymentRequest;
import md.mono_bank.card.entity.CardStatus;
import md.mono_bank.card.entity.PaymentStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfSystemProperty(named = "minibank.db.tests", matches = "true")
class CardPersistenceSafetyTest {
    @Autowired
    private CardTransactions transactions;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private EntityManager entityManager;
    private final UUID customerId = UUID.randomUUID();

    @Test
    void persistedPaymentCanCompleteAfterBlockingWithoutFinalizingTwice() {
        var card = transactions.issue(customerId, UUID.randomUUID(), "Проверка JPA");
        UUID key = UUID.randomUUID();
        var payment = transactions.preparePayment(key, card,
                new PaymentRequest(new BigDecimal("25.00"), "JPA test"), "MDL", null);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        assertThat(transactions.payment(key).orElseThrow().accountId()).isEqualTo(card.accountId());
        transactions.changeStatus(card.id(), customerId, CardStatus.BLOCKED);
        UUID transactionId = UUID.randomUUID();
        assertThat(transactions.completePayment(key, transactionId).changed()).isTrue();
        assertThat(transactions.completePayment(key, transactionId).changed()).isFalse();
        assertThat(transactions.payment(key).orElseThrow().status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(payment.operationId()).isEqualTo(key);
    }

    @AfterEach
    void removeOnlyThisTestsRows() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            entityManager.createNativeQuery("delete from card.card_payments where customer_id = :customer")
                    .setParameter("customer", customerId).executeUpdate();
            entityManager.createNativeQuery("delete from card.cards where customer_id = :customer")
                    .setParameter("customer", customerId).executeUpdate();
        });
    }
}
