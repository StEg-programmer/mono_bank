package md.mono_bank.credit.service;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import md.mono_bank.common.ApiException;
import md.mono_bank.credit.dto.ApplyRequest;
import md.mono_bank.credit.dto.ApplicationResponse;
import md.mono_bank.credit.dto.LoanResponse;
import md.mono_bank.credit.dto.RepaymentResponse;
import md.mono_bank.credit.dto.ScheduleResponse;
import md.mono_bank.credit.entity.ApplicationStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfSystemProperty(named = "minibank.db.tests", matches = "true")
class CreditPersistenceSafetyTest {
    @Autowired
    private CreditTransactions transactions;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private EntityManager entityManager;
    private final UUID customerId = UUID.randomUUID();

    @Test
    void committedRecoveryAndConcurrentFinalizationPreserveOneLoanAndOneInstallment() throws Exception {
        UUID productId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        var request = new ApplyRequest(productId, UUID.randomUUID(), new BigDecimal("10000.00"), 6);
        ApplicationResponse application = transactions.createApplication(customerId,
                transactions.product(productId), request, null);
        ApplicationResponse prepared = transactions.prepareApproval(application, null);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        assertThat(transactions.application(application.id()).disbursementOperationId())
                .isEqualTo(prepared.disbursementOperationId()).isNotNull();
        assertThat(prepared.status()).isEqualTo(ApplicationStatus.DISBURSING);
        assertThatThrownBy(() -> transactions.ensureCanApply(customerId))
                .isInstanceOf(ApiException.class).extracting(error -> ((ApiException) error).code())
                .isEqualTo("APPLICATION_ALREADY_OPEN");

        UUID accountTransaction = UUID.randomUUID(); // Tests local finalization, not Account itself.
        LoanResponse loan;
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> transactions.completeApproval(prepared, accountTransaction));
            var second = workers.submit(() -> transactions.completeApproval(prepared, accountTransaction));
            var a = first.get(15, TimeUnit.SECONDS);
            var b = second.get(15, TimeUnit.SECONDS);
            assertThat(a.value().id()).isEqualTo(b.value().id());
            assertThat(List.of(a.changed(), b.changed())).containsExactlyInAnyOrder(true, false);
            loan = a.value();
        }
        assertThat(transactions.loans(customerId)).hasSize(1);
        assertThatThrownBy(() -> transactions.ensureCanApply(customerId))
                .isInstanceOf(ApiException.class).extracting(error -> ((ApiException) error).code())
                .isEqualTo("ACTIVE_LOAN_EXISTS");
        assertThat(transactions.schedule(loan.id(), customerId).stream().map(ScheduleResponse::principalPart)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("10000");
        assertThatThrownBy(() -> transactions.schedule(loan.id(), UUID.randomUUID()))
                .isInstanceOf(ApiException.class).extracting(error -> ((ApiException) error).status()).isEqualTo(404);

        UUID key = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        RepaymentResponse repayment = transactions.prepareRepayment(customerId, loan.id(), key, source);
        assertThat(transactions.repayment(key).orElseThrow().sourceAccountId()).isEqualTo(source);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        assertThatThrownBy(() -> transactions.prepareRepayment(customerId, loan.id(), UUID.randomUUID(), source))
                .isInstanceOf(ApiException.class).extracting(error -> ((ApiException) error).code())
                .isEqualTo("REPAYMENT_IN_PROGRESS");
        try (var workers = Executors.newFixedThreadPool(2)) {
            UUID paymentTransaction = UUID.randomUUID();
            var first = workers.submit(() -> transactions.completeRepayment(repayment, paymentTransaction));
            var second = workers.submit(() -> transactions.completeRepayment(repayment, paymentTransaction));
            var a = first.get(15, TimeUnit.SECONDS);
            var b = second.get(15, TimeUnit.SECONDS);
            assertThat(a.value().id()).isEqualTo(b.value().id());
            assertThat(List.of(a.changed(), b.changed())).containsExactlyInAnyOrder(true, false);
        }
        List<ScheduleResponse> schedule = transactions.schedule(loan.id(), customerId);
        assertThat(schedule.stream().filter(ScheduleResponse::paid)).hasSize(1);
        BigDecimal remaining = schedule.stream().filter(row -> !row.paid()).map(ScheduleResponse::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(transactions.loans(customerId).get(0).remainingDebt()).isEqualByComparingTo(remaining);
    }

    @AfterEach
    void removeOnlyThisTestsRows() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (String sql : List.of(
                    "delete from credit.repayments where customer_id = :customer",
                    "delete from credit.repayment_schedule where loan_id in (select id from credit.loans where customer_id = :customer)",
                    "delete from credit.loans where customer_id = :customer",
                    "delete from credit.credit_applications where customer_id = :customer")) {
                entityManager.createNativeQuery(sql).setParameter("customer", customerId).executeUpdate();
            }
        });
    }
}
