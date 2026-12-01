package md.mono_bank.card.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.card.client.AccountClient;
import md.mono_bank.card.client.CustomerClient;
import md.mono_bank.card.client.ValidationClient;
import md.mono_bank.card.dto.AccountInfo;
import md.mono_bank.card.dto.CardAdmissionRequest;
import md.mono_bank.card.dto.CardResponse;
import md.mono_bank.card.dto.CustomerName;
import md.mono_bank.card.dto.PaymentRequest;
import md.mono_bank.card.dto.PaymentResponse;
import md.mono_bank.card.entity.CardStatus;
import md.mono_bank.card.entity.PaymentStatus;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Caller;
import md.mono_bank.common.CommitResult;
import md.mono_bank.common.Events;
import md.mono_bank.common.dto.AccountOperationRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Orchestrates typed HTTP clients between already committed local transactions. */
@Service
public class CardService {
    private final CardTransactions transactions;
    private final AccountClient accounts;
    private final CustomerClient customers;
    private final ValidationClient validation;
    private final Events events;

    public CardService(CardTransactions transactions, AccountClient accounts, CustomerClient customers,
            ValidationClient validation, Events events) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.customers = customers;
        this.validation = validation;
        this.events = events;
    }

    public List<CardResponse> list(UUID customerId) {
        return transactions.cards(customerId);
    }

    public CardResponse issue(UUID customerId, UUID accountId, UUID userId) {
        AccountInfo account = accounts.get(accountId);
        Caller.owner(account.customerId(), customerId);
        if (!"ACTIVE".equals(account.status())) {
            throw ApiException.rule("ACCOUNT_BLOCKED");
        }
        CustomerName customer = customers.getName(customerId);
        CardResponse card = transactions.issue(customerId, accountId,
                customer.firstName() + " " + customer.lastName());
        events.audit(userId, customerId, "CARD_ISSUED", card.id(), Map.of("status", card.status().name()));
        return card;
    }

    public CardResponse block(UUID cardId, UUID customerId, UUID userId) {
        CardResponse card = transactions.changeStatus(cardId, customerId, CardStatus.BLOCKED);
        events.audit(userId, customerId, "CARD_BLOCKED", cardId, Map.of("status", card.status().name()));
        return card;
    }

    public CardResponse unblock(UUID cardId, UUID userId) {
        CardResponse card = transactions.changeStatus(cardId, null, CardStatus.ACTIVE);
        events.audit(userId, card.customerId(), "CARD_UNBLOCKED", cardId, Map.of("status", card.status().name()));
        return card;
    }

    public List<PaymentResponse> history(UUID cardId, UUID customerId) {
        return transactions.history(cardId, customerId);
    }

    public PaymentResponse pay(UUID customerId, UUID cardId, UUID operationId, PaymentRequest request, UUID userId) {
        PaymentResponse existing = transactions.payment(operationId).orElse(null);
        if (existing != null) {
            return finish(original(existing, customerId, cardId, request), userId);
        }
        CardResponse card = transactions.ownedCard(cardId, customerId);
        AccountInfo account = accounts.get(card.accountId());
        Caller.owner(account.customerId(), customerId);
        ApiException refusal = null;
        try {
            validation.requireAllowed(new CardAdmissionRequest(customerId, card.status().name(),
                    card.expiresOn(), account.status(), account.currency(), request.amount()));
        } catch (ApiException exception) {
            if (exception.status() != 422) {
                throw exception;
            }
            refusal = exception;
        }
        PaymentResponse prepared;
        try {
            prepared = transactions.preparePayment(operationId, card, request, account.currency(), refusal);
        } catch (DataIntegrityViolationException exception) {
            prepared = transactions.payment(operationId).orElseThrow(() -> exception);
        }
        return finish(original(prepared, customerId, cardId, request), userId);
    }

    private PaymentResponse original(PaymentResponse payment, UUID customerId, UUID cardId, PaymentRequest request) {
        Caller.owner(payment.customerId(), customerId);
        if (!payment.cardId().equals(cardId) || payment.amount().compareTo(request.amount()) != 0
                || !payment.merchant().equals(request.merchant())) {
            throw ApiException.conflict("IDEMPOTENCY_CONFLICT");
        }
        return payment;
    }

    private PaymentResponse outcome(PaymentResponse payment) {
        if (payment.status() == PaymentStatus.REJECTED) {
            throw new ApiException(payment.errorStatus(), payment.rejectReason(), payment.errorMessage());
        }
        return payment;
    }

    private PaymentResponse finish(PaymentResponse payment, UUID userId) {
        if (payment.status() != PaymentStatus.PROCESSING) {
            return outcome(payment);
        }
        UUID transactionId;
        try {
            transactionId = accounts.execute(new AccountOperationRequest(payment.operationId(), "CARD_PAYMENT",
                    payment.customerId(), payment.accountId(), payment.amount()));
        } catch (ApiException exception) {
            if (!exception.isDefinitiveMoneyRefusal()) {
                throw exception;
            }
            return outcome(transactions.rejectPayment(payment.operationId(), exception));
        }
        CommitResult<PaymentResponse> completed;
        try {
            completed = transactions.completePayment(payment.operationId(), transactionId);
        } catch (DataAccessException exception) {
            throw ApiException.unknown();
        }
        if (completed.changed()) {
            events.emit(userId, payment.customerId(), "CARD_PAYMENT", "Оплата картой",
                    "Оплата " + payment.amount() + " " + payment.currency(), "CARD_PAYMENT", payment.id(), Map.of("amount", payment.amount(),
                            "currency", payment.currency(), "status", completed.value().status().name()));
        }
        return outcome(completed.value());
    }
}
