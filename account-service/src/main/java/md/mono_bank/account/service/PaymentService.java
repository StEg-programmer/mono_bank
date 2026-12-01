package md.mono_bank.account.service;

import md.mono_bank.account.client.CurrencyClient;
import md.mono_bank.account.client.LimitClient;
import md.mono_bank.account.client.ValidationClient;
import md.mono_bank.account.dto.ExchangeRequest;
import md.mono_bank.account.dto.InternalOperationRequest;
import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.dto.TransferRequest;
import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountType;
import md.mono_bank.account.entity.Transaction;
import md.mono_bank.account.entity.TransactionType;
import md.mono_bank.account.repository.AccountRepository;
import md.mono_bank.account.repository.TransactionRepository;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.exception.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Все денежные операции. Порядок всегда один (ТЗ, разделы 7.5 и 8.4):
 *   0) повтор? — ищем operationId ПЕРВЫМ, до любых проверок;
 *   1) сетевые вызовы (Validation, Limit, Currency) — ДО транзакции;
 *   2) MoneyService.move — одна транзакция БД с блокировкой счетов;
 *   3) уведомление и аудит — после успеха, их ошибки операцию не ломают.
 */
@Service
public class PaymentService {

    /** Тип уведомления из контракта Notification (docs/api.md). Для перевода, обмена и пополнения — TRANSFER. */
    private static final String NOTIFY_TYPE = "TRANSFER";

    private final MoneyService money;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ValidationClient validation;
    private final LimitClient limits;
    private final CurrencyClient currency;
    private final NotificationClient notification;
    private final AuditClient audit;

    public PaymentService(MoneyService money, AccountRepository accounts, TransactionRepository transactions,
                          ValidationClient validation, LimitClient limits, CurrencyClient currency,
                          NotificationClient notification, AuditClient audit) {
        this.money = money;
        this.accounts = accounts;
        this.transactions = transactions;
        this.validation = validation;
        this.limits = limits;
        this.currency = currency;
        this.notification = notification;
        this.audit = audit;
    }

    /** created=true — операция выполнена сейчас (201), false — это повтор (200). */
    public record Result(TransactionResponse transaction, boolean created) {
    }

    // ===================== Перевод =====================

    public Result transfer(UUID userId, UUID customerId, UUID key, TransferRequest req) {
        Predicate<Transaction> same = t -> t.getType() == TransactionType.TRANSFER
                && Objects.equals(t.getInitiatorCustomerId(), customerId)
                && t.getSourceAccountId().equals(req.sourceAccountId())
                && t.getTargetAccountId().equals(req.targetAccountId())
                && t.getAmount().compareTo(req.amount()) == 0;
        Optional<Result> repeat = findRepeat(key, same);
        if (repeat.isPresent()) {
            return repeat.get();
        }
        if (req.sourceAccountId().equals(req.targetAccountId())) {
            throw BusinessException.unprocessable("SAME_ACCOUNT", "Нельзя перевести на тот же счёт");
        }

        requireCustomerAllowed(customerId);
        Account source = ownCurrentAccount(req.sourceAccountId(), customerId);
        LimitClient.OperationLimits lim = limits.get(source.getCurrency());

        Movement m = new Movement(key, TransactionType.TRANSFER, customerId, req.sourceAccountId(),
                req.targetAccountId(), req.amount(), req.amount(), null, req.description(),
                customerId, null, lim);
        Result result = execute(key, same, () -> money.move(m));

        if (result.created()) {
            notification.send(customerId, NOTIFY_TYPE, "Перевод выполнен",
                    "Переведено " + req.amount() + " " + source.getCurrency());
            audit.log("TRANSFER_COMPLETED", userId, customerId, result.transaction().id(),
                    Map.of("amount", req.amount().toPlainString(), "currency", source.getCurrency()));
        }
        return result;
    }

    // ===================== Обмен валют =====================

    public Result exchange(UUID userId, UUID customerId, UUID key, ExchangeRequest req) {
        Predicate<Transaction> same = t -> t.getType() == TransactionType.EXCHANGE
                && Objects.equals(t.getInitiatorCustomerId(), customerId)
                && t.getSourceAccountId().equals(req.sourceAccountId())
                && t.getTargetAccountId().equals(req.targetAccountId())
                && t.getAmount().compareTo(req.amount()) == 0;
        Optional<Result> repeat = findRepeat(key, same);
        if (repeat.isPresent()) {
            return repeat.get();
        }
        if (req.sourceAccountId().equals(req.targetAccountId())) {
            throw BusinessException.unprocessable("SAME_ACCOUNT", "Нельзя обменять на тот же счёт");
        }

        requireCustomerAllowed(customerId);
        Account source = ownCurrentAccount(req.sourceAccountId(), customerId);
        Account target = ownCurrentAccount(req.targetAccountId(), customerId);
        LimitClient.OperationLimits lim = limits.get(source.getCurrency());   // лимит — в валюте списания

        BigDecimal rate = currency.rate(source.getCurrency(), target.getCurrency());
        BigDecimal targetAmount = req.amount().multiply(rate).setScale(2, RoundingMode.HALF_EVEN);
        if (targetAmount.compareTo(new BigDecimal("0.01")) < 0) {
            throw BusinessException.unprocessable("AMOUNT_TOO_SMALL", "Слишком маленькая сумма для обмена");
        }

        Movement m = new Movement(key, TransactionType.EXCHANGE, customerId, source.getId(), target.getId(),
                req.amount(), targetAmount, rate, "Обмен " + source.getCurrency() + " → " + target.getCurrency(),
                customerId, customerId, lim);
        Result result = execute(key, same, () -> money.move(m));

        if (result.created()) {
            notification.send(customerId, NOTIFY_TYPE, "Обмен валюты",
                    req.amount() + " " + source.getCurrency() + " → " + targetAmount + " " + target.getCurrency());
            audit.log("EXCHANGE_COMPLETED", userId, customerId, result.transaction().id(),
                    Map.of("amount", req.amount().toPlainString(), "rate", rate.toPlainString()));
        }
        return result;
    }

    // ===================== Пополнение (сотрудник) =====================

    public Result deposit(UUID employeeId, UUID key, UUID accountId, BigDecimal amount) {
        Predicate<Transaction> same = t -> t.getType() == TransactionType.DEPOSIT
                && t.getTargetAccountId().equals(accountId)
                && t.getAmount().compareTo(amount) == 0;
        Optional<Result> repeat = findRepeat(key, same);
        if (repeat.isPresent()) {
            return repeat.get();
        }

        Account target = accounts.findById(accountId)
                .filter(a -> a.getType() == AccountType.CURRENT)
                .orElseThrow(() -> BusinessException.notFound("ACCOUNT_NOT_FOUND", "Счёт не найден"));
        Account cash = system("SYS-CASH-" + target.getCurrency());

        Movement m = new Movement(key, TransactionType.DEPOSIT, null, cash.getId(), accountId,
                amount, amount, null, "Пополнение", null, null, null);
        Result result = execute(key, same, () -> money.move(m));

        if (result.created()) {
            notification.send(target.getCustomerId(), NOTIFY_TYPE, "Счёт пополнен",
                    "Зачислено " + amount + " " + target.getCurrency());
            audit.log("DEPOSIT_COMPLETED", employeeId, target.getCustomerId(), result.transaction().id(),
                    Map.of("amount", amount.toPlainString(), "currency", target.getCurrency()));
        }
        return result;
    }

    // ===================== Операции по просьбе Card и Credit =====================

    /**
     * CARD_PAYMENT:      счёт клиента → SYS-MERCHANT-<валюта> (с лимитами)
     * LOAN_DISBURSEMENT: SYS-CREDIT-MDL → счёт клиента
     * LOAN_REPAYMENT:    счёт клиента → SYS-CREDIT-MDL
     * Уведомления по этим операциям отправляют сами Card и Credit.
     */
    public Result internalOperation(InternalOperationRequest req) {
        TransactionType type = req.type();
        boolean clientPays = type == TransactionType.CARD_PAYMENT || type == TransactionType.LOAN_REPAYMENT;
        if (!clientPays && type != TransactionType.LOAN_DISBURSEMENT) {
            throw new BusinessException(400, "UNSUPPORTED_OPERATION", "Тип операции не поддерживается: " + type);
        }

        Predicate<Transaction> same = t -> t.getType() == type
                && Objects.equals(t.getInitiatorCustomerId(), req.customerId())
                && (clientPays ? t.getSourceAccountId() : t.getTargetAccountId()).equals(req.accountId())
                && t.getAmount().compareTo(req.amount()) == 0;
        Optional<Result> repeat = findRepeat(req.operationId(), same);   // повтор — ПЕРВЫМ делом
        if (repeat.isPresent()) {
            return repeat.get();
        }

        Account client = accounts.findById(req.accountId())
                .filter(a -> a.getType() == AccountType.CURRENT && a.isOwnedBy(req.customerId()))
                .orElseThrow(() -> BusinessException.notFound("ACCOUNT_NOT_FOUND", "Счёт не найден"));

        Movement m = switch (type) {
            case CARD_PAYMENT -> new Movement(req.operationId(), type, req.customerId(), client.getId(),
                    system("SYS-MERCHANT-" + client.getCurrency()).getId(), req.amount(), req.amount(), null,
                    "Оплата картой", req.customerId(), null, limits.get(client.getCurrency()));
            case LOAN_DISBURSEMENT -> new Movement(req.operationId(), type, req.customerId(),
                    system("SYS-CREDIT-MDL").getId(), client.getId(), req.amount(), req.amount(), null,
                    "Выдача кредита", null, req.customerId(), null);
            case LOAN_REPAYMENT -> new Movement(req.operationId(), type, req.customerId(), client.getId(),
                    system("SYS-CREDIT-MDL").getId(), req.amount(), req.amount(), null,
                    "Погашение кредита", req.customerId(), null, null);
            default -> throw new IllegalStateException("Неожиданный тип " + type);
        };
        Result result = execute(req.operationId(), same, () -> money.move(m));
        if (result.created()) {
            audit.log(type.name() + "_COMPLETED", null, req.customerId(), result.transaction().id(),
                    Map.of("amount", req.amount().toPlainString(), "currency", client.getCurrency()));
        }
        return result;
    }

    // ===================== общие помощники =====================

    /** Операция с этим ключом уже есть? Те же параметры → старый результат, другие → 409. */
    private Optional<Result> findRepeat(UUID key, Predicate<Transaction> sameRequest) {
        return transactions.findByOperationId(key).map(t -> {
            if (!sameRequest.test(t)) {
                throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Ключ уже использован для другой операции");
            }
            return new Result(TransactionResponse.from(t), false);
        });
    }

    /** Выполнить движение. Если параллельно прошёл запрос с тем же ключом — вернуть его результат. */
    private Result execute(UUID key, Predicate<Transaction> sameRequest, Supplier<Transaction> move) {
        try {
            return new Result(TransactionResponse.from(move.get()), true);
        } catch (DataIntegrityViolationException e) {
            return findRepeat(key, sameRequest).orElseThrow(() ->
                    BusinessException.conflict("OPERATION_IN_PROGRESS", "Операция с этим ключом уже выполняется"));
        }
    }

    private void requireCustomerAllowed(UUID customerId) {
        ValidationClient.Result v = validation.checkTransfer(customerId);
        if (!v.allowed()) {
            throw BusinessException.unprocessable(v.firstReason(), "Операция запрещена");
        }
    }

    private Account ownCurrentAccount(UUID accountId, UUID customerId) {
        return accounts.findById(accountId)
                .filter(a -> a.getType() == AccountType.CURRENT && a.isOwnedBy(customerId))
                .orElseThrow(() -> BusinessException.notFound("ACCOUNT_NOT_FOUND", "Счёт не найден"));
    }

    private Account system(String number) {
        return accounts.findByAccountNumber(number)
                .orElseThrow(() -> new IllegalStateException("Нет системного счёта " + number + " — проверьте миграцию V2"));
    }
}
