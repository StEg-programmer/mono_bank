package md.mono_bank.credit.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Events;
import md.mono_bank.common.dto.AccountOperationRequest;
import md.mono_bank.credit.client.AccountClient;
import md.mono_bank.credit.client.LimitClient;
import md.mono_bank.credit.client.ValidationClient;
import md.mono_bank.credit.dto.RepaymentResponse;
import md.mono_bank.credit.dto.ApplicationResponse;
import md.mono_bank.credit.entity.ApplicationStatus;
import md.mono_bank.credit.entity.RepaymentStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CreditServiceTest {
    private final CreditTransactions transactions = mock(CreditTransactions.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final LimitClient limits = mock(LimitClient.class);
    private final ValidationClient validation = mock(ValidationClient.class);
    private final Events events = mock(Events.class);
    private final CreditService service = new CreditService(transactions, accounts, limits, validation, events);
    private final UUID userId = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID loan = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();
    private final UUID source = UUID.randomUUID();

    @Test
    void completedRepaymentRetryDoesNotRecheckRepaidLoanOrChooseANewInstallment() {
        RepaymentResponse saved = repayment(RepaymentStatus.COMPLETED);
        when(transactions.repayment(key)).thenReturn(Optional.of(saved));
        assertThat(service.repay(owner, loan, key, source, userId)).isEqualTo(saved);
        verifyNoInteractions(accounts, limits, validation, events);
        verify(transactions, never()).prepareRepayment(any(), any(), any(), any());
    }

    @Test
    void originalSourceAndCallerAreCheckedBeforeRecovery() {
        when(transactions.repayment(key)).thenReturn(Optional.of(repayment(RepaymentStatus.PROCESSING)));
        assertThatThrownBy(() -> service.repay(owner, loan, key, UUID.randomUUID(), userId))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).code())
                .isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThatThrownBy(() -> service.repay(UUID.randomUUID(), loan, key, source, userId))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).status())
                .isEqualTo(404);
        verifyNoInteractions(accounts);
    }

    @Test
    void unknownResultUsesPersistedSourceAmountAndKeyWithoutRejectingTheRepayment() {
        RepaymentResponse saved = repayment(RepaymentStatus.PROCESSING);
        when(transactions.repayment(key)).thenReturn(Optional.of(saved));
        when(accounts.execute(new AccountOperationRequest(key, "LOAN_REPAYMENT", owner, source, saved.amount())))
                .thenThrow(ApiException.unknown());
        assertThatThrownBy(() -> service.repay(owner, loan, key, source, userId)).isInstanceOf(ApiException.class);
        verify(transactions, never()).rejectRepayment(any(), any());
        verifyNoInteractions(events, limits, validation);
    }

    @Test
    void employeeDecisionAuditsActorSeparatelyFromAffectedCustomer() {
        UUID applicationId = UUID.randomUUID();
        var application = new ApplicationResponse(applicationId, owner, UUID.randomUUID(), source,
                BigDecimal.TEN, 6, BigDecimal.TEN, "Consumer", ApplicationStatus.REJECTED,
                "APPLICATION_REJECTED", 422, "Reason", null, Instant.now());
        when(transactions.application(applicationId)).thenReturn(application);
        when(transactions.rejectApplication(application, "Reason")).thenReturn(application);

        service.reject(applicationId, "Reason", userId);

        verify(events).audit(userId, owner, "CREDIT_APPLICATION_REJECTED", applicationId,
                Map.of("status", "REJECTED"));
    }
    private RepaymentResponse repayment(RepaymentStatus status) {
        return new RepaymentResponse(UUID.randomUUID(), loan, UUID.randomUUID(), owner, key, source,
                new BigDecimal("897.87"), status, UUID.randomUUID(), null, null, null, Instant.now());
    }
}
