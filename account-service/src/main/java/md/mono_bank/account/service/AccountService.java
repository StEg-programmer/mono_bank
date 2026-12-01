package md.mono_bank.account.service;

import md.mono_bank.account.client.ValidationClient;
import md.mono_bank.account.dto.AccountResponse;
import md.mono_bank.account.dto.StatementResponse;
import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountType;
import md.mono_bank.account.repository.AccountRepository;
import md.mono_bank.account.repository.TransactionRepository;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Счета: открыть, посмотреть, история, выписка. Деньги здесь не двигаются. */
@Service
public class AccountService {

    private static final Set<String> CURRENCIES = Set.of("MDL", "EUR", "USD");
    private static final int MAX_PERIOD_DAYS = 31;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ValidationClient validation;
    private final AuditClient audit;
    private final ZoneId dayZone;

    public AccountService(AccountRepository accounts, TransactionRepository transactions,
                          ValidationClient validation, AuditClient audit, ZoneId dayZone) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.validation = validation;
        this.audit = audit;
        this.dayZone = dayZone;
    }

    public AccountResponse open(UUID userId, UUID customerId, String currency) {
        String cur = currency.trim().toUpperCase();
        if (!CURRENCIES.contains(cur)) {
            throw BusinessException.unprocessable("CURRENCY_NOT_SUPPORTED", "Поддерживаются MDL, EUR, USD");
        }
        // Сетевой вызов — до записи: заблокированный клиент счёт не откроет
        ValidationClient.Result v = validation.checkTransfer(customerId);
        if (!v.allowed()) {
            throw BusinessException.unprocessable(v.firstReason(), "Открытие счёта запрещено");
        }
        Account account = accounts.save(Account.openCurrent(customerId, newAccountNumber(), cur));
        audit.log("ACCOUNT_OPENED", userId, customerId, account.getId(), Map.of("currency", cur));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> myAccounts(UUID customerId) {
        return accounts.findByCustomerIdAndTypeOrderByCreatedAt(customerId, AccountType.CURRENT).stream()
                .map(AccountResponse::from).toList();
    }

    /** customerId == null — смотрит сотрудник, ему можно любой клиентский счёт. */
    @Transactional(readOnly = true)
    public AccountResponse get(UUID accountId, UUID customerId) {
        return AccountResponse.from(find(accountId, customerId));
    }

    /** Для внутренних сервисов (Card, Credit, Document): владелец, валюта, статус. */
    @Transactional(readOnly = true)
    public AccountResponse getInternal(UUID accountId) {
        return AccountResponse.from(find(accountId, null));
    }

    /** История операций по счёту. from/to — даты включительно; по умолчанию последние 31 день. */
    @Transactional(readOnly = true)
    public List<TransactionResponse> history(UUID accountId, UUID customerId, LocalDate from, LocalDate to) {
        Account account = find(accountId, customerId);
        LocalDate end = to != null ? to : LocalDate.now(dayZone);
        LocalDate start = from != null ? from : end.minusDays(MAX_PERIOD_DAYS - 1);
        checkPeriod(start, end);
        return transactions.findByAccountAndPeriod(account.getId(), startOf(start), startOf(end.plusDays(1)))
                .stream().map(TransactionResponse::from).toList();
    }

    /**
     * Выписка: остаток на начало, на конец и операции за период (даты включительно, не больше 31 дня).
     * Остаток на момент T = баланс сейчас − всё пришедшее после T + всё ушедшее после T.
     * REPEATABLE_READ — чтобы баланс и суммы читались из одного «снимка» базы.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StatementResponse statement(UUID accountId, LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        Account a = find(accountId, null);
        Instant start = startOf(from);
        Instant end = startOf(to.plusDays(1));

        BigDecimal opening = balanceAt(a, start);
        BigDecimal closing = balanceAt(a, end);
        List<TransactionResponse> ops = transactions.findByAccountAndPeriod(a.getId(), start, end).stream()
                .map(TransactionResponse::from).toList();
        return new StatementResponse(a.getId(), a.getCustomerId(), a.getAccountNumber(), a.getCurrency(),
                from, to, opening, closing, ops);
    }

    private BigDecimal balanceAt(Account a, Instant moment) {
        BigDecimal incomingAfter = transactions.sumAllIncomingSince(a.getId(), moment);
        BigDecimal outgoingAfter = transactions.sumAllOutgoingSince(a.getId(), moment);
        return a.getBalance().subtract(incomingAfter).add(outgoingAfter);
    }

    private void checkPeriod(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessException(400, "INVALID_PERIOD", "Дата from позже даты to");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS) {
            throw BusinessException.unprocessable("PERIOD_TOO_LONG", "Период не больше " + MAX_PERIOD_DAYS + " дней");
        }
    }

    /** Только клиентские счета. customerId != null — проверяем владельца: чужой счёт = «не найден». */
    private Account find(UUID accountId, UUID customerId) {
        return accounts.findById(accountId)
                .filter(a -> a.getType() == AccountType.CURRENT)
                .filter(a -> customerId == null || a.isOwnedBy(customerId))
                .orElseThrow(() -> BusinessException.notFound("ACCOUNT_NOT_FOUND", "Счёт не найден"));
    }

    private Instant startOf(LocalDate day) {
        return day.atStartOfDay(dayZone).toInstant();
    }

    /** Номер вида MB + 20 цифр. Повторяем, если вдруг такой уже есть. */
    private String newAccountNumber() {
        String number;
        do {
            StringBuilder sb = new StringBuilder("MB");
            for (int i = 0; i < 20; i++) {
                sb.append(RANDOM.nextInt(10));
            }
            number = sb.toString();
        } while (accounts.existsByAccountNumber(number));
        return number;
    }
}
