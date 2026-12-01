package md.mono_bank.card.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.card.client.AccountClient;
import md.mono_bank.card.client.CustomerClient;
import md.mono_bank.card.client.ValidationClient;
import md.mono_bank.card.dto.PaymentRequest;
import md.mono_bank.card.dto.PaymentResponse;
import md.mono_bank.card.entity.PaymentStatus;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Events;
import md.mono_bank.common.dto.AccountOperationRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CardServiceTest {
    private final CardTransactions transactions = mock(CardTransactions.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final CustomerClient customers = mock(CustomerClient.class);
    private final ValidationClient validation = mock(ValidationClient.class);
    private final Events events = mock(Events.class);
    private final CardService service = new CardService(transactions, accounts, customers, validation, events);
    private final UUID userId = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID card = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();

    @Test
    void completedRetryDoesNotCheckMutableCardOrCallAccount() {
        PaymentResponse saved = payment(PaymentStatus.COMPLETED);
        when(transactions.payment(key)).thenReturn(Optional.of(saved));
        assertThat(service.pay(owner, card, key, new PaymentRequest(new BigDecimal("200"), "Shop"), userId))
                .isEqualTo(saved);
        verifyNoInteractions(accounts, customers, validation, events);
        verify(transactions, never()).ownedCard(any(), any());
    }

    @Test
    void conflictAndForeignRetryCannotAccessAnotherOperation() {
        when(transactions.payment(key)).thenReturn(Optional.of(payment(PaymentStatus.COMPLETED)));
        assertThatThrownBy(() -> service.pay(owner, card, key, new PaymentRequest(BigDecimal.ONE, "Shop"), userId))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).code())
                .isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThatThrownBy(() -> service.pay(UUID.randomUUID(), card, key,
                new PaymentRequest(new BigDecimal("200"), "Shop"), userId))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).status())
                .isEqualTo(404);
        verifyNoInteractions(accounts, events);
    }

    @Test
    void unknownResultResendsOnlyThePersistedRequest() {
        PaymentResponse saved = payment(PaymentStatus.PROCESSING);
        when(transactions.payment(key)).thenReturn(Optional.of(saved));
        when(accounts.execute(new AccountOperationRequest(key, "CARD_PAYMENT", owner, account, saved.amount())))
                .thenThrow(ApiException.unknown());
        assertThatThrownBy(() -> service.pay(owner, card, key,
                new PaymentRequest(new BigDecimal("200"), "Shop"), userId))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).code())
                .isEqualTo("OPERATION_RESULT_UNKNOWN");
        verify(transactions, never()).rejectPayment(any(), any());
        verifyNoInteractions(events, validation);
    }

    private PaymentResponse payment(PaymentStatus status) {
        return new PaymentResponse(UUID.randomUUID(), key, owner, card, account, new BigDecimal("200.00"),
                "MDL", "Shop", status, UUID.randomUUID(), null, null, null, Instant.now());
    }
}
