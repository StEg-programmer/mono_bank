package md.mono_bank.account.service;

import md.mono_bank.account.client.LimitClient;
import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountStatus;
import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;
import md.mono_bank.account.repository.AccountRepository;
import md.mono_bank.account.repository.TransactionRepository;
import md.mono_bank.common.exception.BusinessException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Главные правила движения денег. База — заглушка, проверяем только логику MoneyService.
 * (Что блокировка реально защищает от параллельных переводов, покажет тест с настоящей базой.)
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MoneyServiceTest {

    private static final LimitClient.OperationLimits LIMITS =
            new LimitClient.OperationLimits("MDL", new BigDecimal("10000"), new BigDecimal("20000"));

    @Mock
    private AccountRepository accounts;
    @Mock
    private TransactionRepository transactions;

    private MoneyService service;
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private Account aliceMdl;
    private Account bobMdl;

    @BeforeEach
    void setUp() {
        service = new MoneyService(accounts, transactions, ZoneId.of("Europe/Chisinau"));
        aliceMdl = account(alice, "MDL", "1000.00");
        bobMdl = account(bob, "MDL", "0");
        when(transactions.saveAndFlush(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactions.sumOutgoingSince(any(), any(), any())).thenReturn(BigDecimal.ZERO);
    }

    private Account account(UUID owner, String currency, String balance) {
        Account a = Account.openCurrent(owner, "MB" + UUID.randomUUID().toString().substring(0, 8), currency);
        a.credit(new BigDecimal(balance));
        when(accounts.findByIdForUpdate(a.getId())).thenReturn(Optional.of(a));
        return a;
    }

    private Movement transfer(Account from, Account to, String amount, UUID mustOwn, LimitClient.OperationLimits limits) {
        BigDecimal sum = new BigDecimal(amount);
        return new Movement(UUID.randomUUID(), TransactionType.TRANSFER, mustOwn, from.getId(), to.getId(),
                sum, sum, null, "тест", mustOwn, null, limits);
    }

    @Test
    void transferMovesMoneyFromOneAccountToAnother() {
        Transaction tx = service.move(transfer(aliceMdl, bobMdl, "150.00", alice, LIMITS));

        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("850.00");
        assertThat(bobMdl.getBalance()).isEqualByComparingTo("150.00");
        assertThat(tx.getAmount()).isEqualByComparingTo("150.00");
        assertThat(tx.getSourceAccountId()).isEqualTo(aliceMdl.getId());
        assertThat(tx.getTargetAccountId()).isEqualTo(bobMdl.getId());
        verify(transactions).saveAndFlush(any(Transaction.class));
    }

    @Test
    void notEnoughMoneyIsRejectedAndBalancesDoNotChange() {
        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "1000.01", alice, LIMITS)), 422, "INSUFFICIENT_FUNDS");

        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(bobMdl.getBalance()).isEqualByComparingTo("0");
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void wholeBalanceCanBeSpent() {
        service.move(transfer(aliceMdl, bobMdl, "1000.00", alice, LIMITS));

        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void someoneElsesAccountLooksLikeNotFound() {
        // Боб пытается списать со счёта Алисы
        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "10.00", bob, LIMITS)), 404, "ACCOUNT_NOT_FOUND");
        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void blockedAccountCannotSendMoney() {
        aliceMdl.setStatus(AccountStatus.BLOCKED);

        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "10.00", alice, LIMITS)), 422, "ACCOUNT_BLOCKED");
    }

    @Test
    void blockedAccountCannotReceiveMoney() {
        bobMdl.setStatus(AccountStatus.BLOCKED);

        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "10.00", alice, LIMITS)), 422, "ACCOUNT_BLOCKED");
    }

    @Test
    void transferBetweenDifferentCurrenciesIsRejected() {
        Account bobEur = account(bob, "EUR", "0");

        assertBusiness(() -> service.move(transfer(aliceMdl, bobEur, "10.00", alice, LIMITS)), 422, "CURRENCY_MISMATCH");
    }

    @Test
    void singleOperationLimitIsChecked() {
        var small = new LimitClient.OperationLimits("MDL", new BigDecimal("100"), new BigDecimal("1000"));

        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "100.01", alice, small)), 422, "TRANSFER_LIMIT_EXCEEDED");
    }

    @Test
    void dailyLimitCountsWhatWasAlreadySpentToday() {
        var limits = new LimitClient.OperationLimits("MDL", new BigDecimal("1000"), new BigDecimal("1000"));
        when(transactions.sumOutgoingSince(any(), any(), any())).thenReturn(new BigDecimal("900.00"));

        // 900 уже потрачено сегодня + 150 сейчас = 1050 > 1000
        assertBusiness(() -> service.move(transfer(aliceMdl, bobMdl, "150.00", alice, limits)), 422, "DAILY_LIMIT_EXCEEDED");
    }

    @Test
    void dailyLimitExactlyReachedIsAllowed() {
        var limits = new LimitClient.OperationLimits("MDL", new BigDecimal("1000"), new BigDecimal("1000"));
        when(transactions.sumOutgoingSince(any(), any(), any())).thenReturn(new BigDecimal("900.00"));

        service.move(transfer(aliceMdl, bobMdl, "100.00", alice, limits));

        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("900.00");
    }

    @Test
    void withoutLimitsNoLimitCheckIsDone() {
        // пополнение и кредитные операции идут без лимитов
        service.move(transfer(aliceMdl, bobMdl, "500.00", alice, null));

        verify(transactions, never()).sumOutgoingSince(any(), any(), any());
    }

    @Test
    void accountsAreLockedInTheSameOrderWhateverTheDirection() {
        // Перевод в одну и в другую сторону блокирует счета в одном порядке (по UUID) — значит, нет deadlock
        Account first = aliceMdl.getId().compareTo(bobMdl.getId()) < 0 ? aliceMdl : bobMdl;
        Account second = first == aliceMdl ? bobMdl : aliceMdl;
        bobMdl.credit(new BigDecimal("1000.00"));

        service.move(transfer(aliceMdl, bobMdl, "10.00", alice, LIMITS));
        service.move(transfer(bobMdl, aliceMdl, "10.00", bob, LIMITS));

        InOrder order = inOrder(accounts);
        order.verify(accounts).findByIdForUpdate(first.getId());
        order.verify(accounts).findByIdForUpdate(second.getId());
        order.verify(accounts).findByIdForUpdate(first.getId());
        order.verify(accounts).findByIdForUpdate(second.getId());
    }

    @Test
    void exchangeCreditsConvertedAmount() {
        Account aliceEur = account(alice, "EUR", "0");
        Movement exchange = new Movement(UUID.randomUUID(), TransactionType.EXCHANGE, alice, aliceMdl.getId(),
                aliceEur.getId(), new BigDecimal("1000.00"), new BigDecimal("52.00"), new BigDecimal("0.052"),
                "обмен", alice, alice, LIMITS);

        service.move(exchange);

        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("0");
        assertThat(aliceEur.getBalance()).isEqualByComparingTo("52.00");
    }

    @Test
    void committedKeyIsDetectedUnderLocksBeforeBlockedAccountOrInsufficientBalance() {
        Movement request = transfer(aliceMdl, bobMdl, "1000.00", alice, LIMITS);
        Transaction committed = new Transaction(request.operationId(), TransactionType.TRANSFER,
                alice, aliceMdl, bobMdl, request.amount(), request.amount(), null, null);
        aliceMdl.debit(new BigDecimal("1000.00"));
        aliceMdl.setStatus(AccountStatus.BLOCKED);
        when(transactions.findByOperationId(request.operationId())).thenReturn(Optional.of(committed));

        assertThatThrownBy(() -> service.move(request)).isInstanceOf(DataIntegrityViolationException.class);

        verify(transactions, never()).saveAndFlush(any());
        assertThat(aliceMdl.getBalance()).isEqualByComparingTo("0");
    }
    private static void assertBusiness(ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}
