package md.mono_bank.account.service;

import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountType;
import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;
import md.mono_bank.account.repository.AccountRepository;
import md.mono_bank.account.repository.TransactionRepository;
import md.mono_bank.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;

/**
 * Сердце проекта: движение денег в ОДНОЙ транзакции базы данных.
 * Здесь нет ни одного вызова других сервисов — всё сетевое делается до этого метода.
 */
@Service
public class MoneyService {

    /** Какие операции учитываются в суточном лимите (ТЗ, раздел 8.4). */
    public static final Set<TransactionType> LIMITED_TYPES =
            EnumSet.of(TransactionType.TRANSFER, TransactionType.EXCHANGE, TransactionType.CARD_PAYMENT);

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ZoneId dayZone;

    public MoneyService(AccountRepository accounts, TransactionRepository transactions, ZoneId dayZone) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.dayZone = dayZone;
    }

    @Transactional
    public Transaction move(Movement m) {
        // 1. Блокируем оба счёта ВСЕГДА в одном порядке (по UUID).
        //    Иначе встречные переводы A→B и B→A могут ждать друг друга вечно (deadlock).
        boolean sourceFirst = m.sourceAccountId().compareTo(m.targetAccountId()) < 0;
        Account first = lock(sourceFirst ? m.sourceAccountId() : m.targetAccountId());
        Account second = lock(sourceFirst ? m.targetAccountId() : m.sourceAccountId());
        Account from = sourceFirst ? first : second;
        Account to = sourceFirst ? second : first;

        // Another request with this key may have committed while we waited for the locks.
        // Roll back this attempt; PaymentService rereads and compares the original request
        // outside this transaction, returning the committed result without new validations.
        if (transactions.findByOperationId(m.operationId()).isPresent()) {
            throw new DataIntegrityViolationException("Operation already committed");
        }
        // 2. Все проверки — уже под блокировкой, на свежих данных
        if (m.mustOwnSource() != null && !from.isOwnedBy(m.mustOwnSource())) {
            throw notFound();                       // чужой счёт прячем как «не найден»
        }
        if (m.mustOwnTarget() != null && !to.isOwnedBy(m.mustOwnTarget())) {
            throw notFound();
        }
        if (m.type() == TransactionType.TRANSFER && to.getType() != AccountType.CURRENT) {
            throw notFound();                       // на системный счёт банка перевести нельзя
        }
        if (!from.isActive() || !to.isActive()) {
            throw BusinessException.unprocessable("ACCOUNT_BLOCKED", "Счёт заблокирован или закрыт");
        }
        boolean sameCurrency = from.getCurrency().equals(to.getCurrency());
        if (m.exchangeRate() == null && !sameCurrency) {
            throw BusinessException.unprocessable("CURRENCY_MISMATCH", "Валюты счетов не совпадают");
        }
        if (m.exchangeRate() != null && sameCurrency) {
            throw BusinessException.unprocessable("SAME_CURRENCY", "Для обмена нужны счета в разных валютах");
        }
        if (m.limits() != null) {
            checkLimits(from, m);
        }
        if (from.getBalance().compareTo(m.amount()) < 0) {
            throw BusinessException.unprocessable("INSUFFICIENT_FUNDS", "Недостаточно средств на счёте");
        }

        // 3. Двигаем деньги и пишем журнал
        from.debit(m.amount());
        to.credit(m.targetAmount());
        Transaction tx = new Transaction(m.operationId(), m.type(), m.initiatorCustomerId(), from, to,
                m.amount(), m.targetAmount(), m.exchangeRate(), m.description());
        // saveAndFlush: если такой operationId уже есть (параллельный повтор), ошибка UNIQUE вылетит здесь
        return transactions.saveAndFlush(tx);
        // Выход из метода = COMMIT. Любое исключение выше = ROLLBACK, деньги не тронуты.
    }

    private void checkLimits(Account from, Movement m) {
        if (m.amount().compareTo(m.limits().singleLimit()) > 0) {
            throw BusinessException.unprocessable("TRANSFER_LIMIT_EXCEEDED",
                    "Превышен лимит одной операции: " + m.limits().singleLimit() + " " + from.getCurrency());
        }
        // Сутки начинаются в 00:00 по Кишинёву. Счёт заблокирован, поэтому параллельные расходы считаются честно
        var dayStart = LocalDate.now(dayZone).atStartOfDay(dayZone).toInstant();
        BigDecimal spentToday = transactions.sumOutgoingSince(from.getId(), LIMITED_TYPES, dayStart);
        if (spentToday.add(m.amount()).compareTo(m.limits().dailyLimit()) > 0) {
            throw BusinessException.unprocessable("DAILY_LIMIT_EXCEEDED",
                    "Превышен суточный лимит: " + m.limits().dailyLimit() + " " + from.getCurrency());
        }
    }

    private Account lock(java.util.UUID id) {
        return accounts.findByIdForUpdate(id).orElseThrow(MoneyService::notFound);
    }

    private static BusinessException notFound() {
        return BusinessException.notFound("ACCOUNT_NOT_FOUND", "Счёт не найден");
    }
}
