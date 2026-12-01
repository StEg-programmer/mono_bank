package md.mono_bank.account.service;

import md.mono_bank.account.client.CurrencyClient;
import md.mono_bank.account.client.LimitClient;
import md.mono_bank.account.client.ValidationClient;
import md.mono_bank.account.dto.ExchangeRequest;
import md.mono_bank.account.dto.InternalOperationRequest;
import md.mono_bank.account.dto.TransferRequest;
import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;
import md.mono_bank.account.repository.AccountRepository;
import md.mono_bank.account.repository.TransactionRepository;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.exception.BusinessException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Повторы, отказы Validation и порядок шагов в денежных операциях. Все соседи — заглушки. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentServiceTest {

    private static final LimitClient.OperationLimits LIMITS =
            new LimitClient.OperationLimits("MDL", new BigDecimal("10000"), new BigDecimal("20000"));

    @Mock private MoneyService money;
    @Mock private AccountRepository accounts;
    @Mock private TransactionRepository transactions;
    @Mock private ValidationClient validation;
    @Mock private LimitClient limits;
    @Mock private CurrencyClient currency;
    @Mock private NotificationClient notification;
    @Mock private AuditClient audit;

    private PaymentService service;
    private final UUID actor = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private Account source;
    private Account target;

    @BeforeEach
    void setUp() {
        service = new PaymentService(money, accounts, transactions, validation, limits, currency, notification, audit);
        source = Account.openCurrent(customer, "MB0001", "MDL");
        target = Account.openCurrent(UUID.randomUUID(), "MB0002", "MDL");
        when(accounts.findById(source.getId())).thenReturn(Optional.of(source));
        when(accounts.findById(target.getId())).thenReturn(Optional.of(target));
        when(validation.checkTransfer(customer)).thenReturn(new ValidationClient.Result(true, List.of()));
        when(limits.get("MDL")).thenReturn(LIMITS);
        when(transactions.findByOperationId(any())).thenReturn(Optional.empty());
    }

    private Transaction tx(UUID key, String amount) {
        BigDecimal sum = new BigDecimal(amount);
        return new Transaction(key, TransactionType.TRANSFER, customer, source, target, sum, sum, null, null);
    }

    private TransferRequest request(String amount) {
        return new TransferRequest(source.getId(), target.getId(), new BigDecimal(amount), null);
    }

    @Test
    void firstTransferIsExecutedAndNotified() {
        UUID key = UUID.randomUUID();
        when(money.move(any())).thenReturn(tx(key, "150.00"));

        PaymentService.Result result = service.transfer(actor, customer, key, request("150.00"));

        assertThat(result.created()).isTrue();
        verify(money).move(any());
        verify(notification).send(eq(customer), eq("TRANSFER"), anyString(), anyString());
    }

    @Test
    void repeatWithSameKeyReturnsOldOperationAndMovesNothing() {
        UUID key = UUID.randomUUID();
        Transaction old = tx(key, "150.00");
        when(transactions.findByOperationId(key)).thenReturn(Optional.of(old));

        PaymentService.Result result = service.transfer(actor, customer, key, request("150.00"));

        assertThat(result.created()).isFalse();
        assertThat(result.transaction().id()).isEqualTo(old.getId());
        verify(money, never()).move(any());
        verify(validation, never()).checkTransfer(any());      // повтор проверяется ДО остальных проверок
        verify(notification, never()).send(any(), any(), any(), any());
    }

    @Test
    void sameKeyWithDifferentAmountIs409() {
        UUID key = UUID.randomUUID();
        when(transactions.findByOperationId(key)).thenReturn(Optional.of(tx(key, "150.00")));

        assertBusiness(() -> service.transfer(actor, customer, key, request("151.00")), 409, "IDEMPOTENCY_CONFLICT");
        verify(money, never()).move(any());
    }

    @Test
    void validationRefusalIs422WithItsReason() {
        when(validation.checkTransfer(customer)).thenReturn(new ValidationClient.Result(false, List.of("CUSTOMER_BLOCKED")));

        assertBusiness(() -> service.transfer(actor, customer, UUID.randomUUID(), request("10.00")), 422, "CUSTOMER_BLOCKED");
        verify(money, never()).move(any());
    }

    @Test
    void transferToTheSameAccountIsRejected() {
        TransferRequest same = new TransferRequest(source.getId(), source.getId(), new BigDecimal("10"), null);

        assertBusiness(() -> service.transfer(actor, customer, UUID.randomUUID(), same), 422, "SAME_ACCOUNT");
    }

    @Test
    void sourceAccountOfAnotherCustomerIs404() {
        TransferRequest foreign = new TransferRequest(target.getId(), source.getId(), new BigDecimal("10"), null);

        assertBusiness(() -> service.transfer(actor, customer, UUID.randomUUID(), foreign), 404, "ACCOUNT_NOT_FOUND");
        verify(money, never()).move(any());
    }

    @Test
    void parallelDuplicateReturnsTheOperationThatWon() {
        // два одинаковых запроса пришли одновременно: наш упал на UNIQUE, а другой успел сохранить операцию
        UUID key = UUID.randomUUID();
        Transaction winner = tx(key, "150.00");
        when(transactions.findByOperationId(key)).thenReturn(Optional.empty(), Optional.of(winner));
        when(money.move(any())).thenThrow(new DataIntegrityViolationException("duplicate operation_id"));

        PaymentService.Result result = service.transfer(actor, customer, key, request("150.00"));

        assertThat(result.created()).isFalse();
        assertThat(result.transaction().id()).isEqualTo(winner.getId());
        verify(notification, never()).send(any(), any(), any(), any());
    }

    @Test
    void exchangeUsesCurrentRateAndRoundsToCents() {
        Account eur = Account.openCurrent(customer, "MB0003", "EUR");
        when(accounts.findById(eur.getId())).thenReturn(Optional.of(eur));
        when(currency.rate("MDL", "EUR")).thenReturn(new BigDecimal("0.05200000"));
        when(money.move(any())).thenAnswer(inv -> {
            Movement m = inv.getArgument(0);
            return new Transaction(m.operationId(), m.type(), customer, source, eur, m.amount(), m.targetAmount(),
                    m.exchangeRate(), null);
        });

        service.exchange(actor, customer, UUID.randomUUID(), new ExchangeRequest(source.getId(), eur.getId(), new BigDecimal("1000.00")));

        ArgumentCaptor<Movement> captor = ArgumentCaptor.forClass(Movement.class);
        verify(money).move(captor.capture());
        assertThat(captor.getValue().targetAmount()).isEqualByComparingTo("52.00");
        assertThat(captor.getValue().mustOwnTarget()).isEqualTo(customer);   // обмен только между своими счетами
    }

    @Test
    void internalOperationRejectsUnsupportedType() {
        InternalOperationRequest req = new InternalOperationRequest(UUID.randomUUID(), TransactionType.TRANSFER,
                customer, source.getId(), new BigDecimal("10"));

        assertBusiness(() -> service.internalOperation(req), 400, "UNSUPPORTED_OPERATION");
    }

    @Test
    void cardPaymentRepeatWithSameOperationIdMovesNothing() {
        UUID operationId = UUID.randomUUID();
        Account merchant = Account.openCurrent(UUID.randomUUID(), "SYS", "MDL");
        Transaction old = new Transaction(operationId, TransactionType.CARD_PAYMENT, customer, source, merchant,
                new BigDecimal("250.00"), new BigDecimal("250.00"), null, null);
        when(transactions.findByOperationId(operationId)).thenReturn(Optional.of(old));

        PaymentService.Result result = service.internalOperation(new InternalOperationRequest(operationId,
                TransactionType.CARD_PAYMENT, customer, source.getId(), new BigDecimal("250.00")));

        assertThat(result.created()).isFalse();
        verify(money, never()).move(any());
    }

    private static void assertBusiness(ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}
