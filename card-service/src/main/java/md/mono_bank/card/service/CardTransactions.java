package md.mono_bank.card.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.card.dto.CardResponse;
import md.mono_bank.card.dto.PaymentRequest;
import md.mono_bank.card.dto.PaymentResponse;
import md.mono_bank.card.entity.Card;
import md.mono_bank.card.entity.CardPayment;
import md.mono_bank.card.entity.CardStatus;
import md.mono_bank.card.entity.PaymentStatus;
import md.mono_bank.card.repository.CardPaymentRepository;
import md.mono_bank.card.repository.CardRepository;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Caller;
import md.mono_bank.common.CommitResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Short local transactions only. No HTTP calls belong in this bean. */
@Service
public class CardTransactions {
    private final CardRepository cards;
    private final CardPaymentRepository payments;
    private final Clock clock;

    public CardTransactions(CardRepository cards, CardPaymentRepository payments, Clock clock) {
        this.cards = cards;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CardResponse ownedCard(UUID cardId, UUID customerId) {
        Card card = cards.findById(cardId).orElseThrow(ApiException::notFound);
        Caller.owner(card.getCustomerId(), customerId);
        return CardResponse.from(card);
    }

    @Transactional(readOnly = true)
    public List<CardResponse> cards(UUID customerId) {
        return cards.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(CardResponse::from).toList();
    }

    @Transactional
    public CardResponse issue(UUID customerId, UUID accountId, String holderName) {
        long sequence = cards.nextCardNumber();
        Card card = new Card();
        card.setCustomerId(customerId);
        card.setAccountId(accountId);
        card.setCardNumber("VIRTUAL-" + String.format("%06d", sequence));
        card.setLast4(String.format("%04d", sequence % 10000));
        card.setHolderName(holderName);
        card.setStatus(CardStatus.ACTIVE);
        card.setExpiresOn(LocalDate.now(clock).plusYears(3));
        card.setCreatedAt(clock.instant());
        return CardResponse.from(cards.saveAndFlush(card));
    }

    @Transactional
    public CardResponse changeStatus(UUID cardId, UUID customerId, CardStatus status) {
        Card card = cards.findLockedById(cardId).orElseThrow(ApiException::notFound);
        if (customerId != null) {
            Caller.owner(card.getCustomerId(), customerId);
        }
        card.setStatus(status);
        return CardResponse.from(cards.saveAndFlush(card));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> history(UUID cardId, UUID customerId) {
        Card card = cards.findById(cardId).orElseThrow(ApiException::notFound);
        if (customerId != null) {
            Caller.owner(card.getCustomerId(), customerId);
        }
        return payments.findByCardIdAndCustomerIdOrderByCreatedAtDesc(cardId, card.getCustomerId()).stream()
                .map(PaymentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Optional<PaymentResponse> payment(UUID operationId) {
        return payments.findByOperationId(operationId).map(PaymentResponse::from);
    }

    @Transactional
    public PaymentResponse preparePayment(UUID operationId, CardResponse snapshot,
            PaymentRequest request, String currency, ApiException refusal) {
        Optional<CardPayment> existing = payments.findByOperationId(operationId);
        if (existing.isPresent()) {
            return PaymentResponse.from(existing.get());
        }
        Card card = cards.findLockedById(snapshot.id()).orElseThrow(ApiException::notFound);
        Caller.owner(card.getCustomerId(), snapshot.customerId());
        ApiException rejection = refusal;
        if (rejection == null && card.getStatus() != CardStatus.ACTIVE) {
            rejection = ApiException.rule("CARD_BLOCKED");
        }
        if (rejection == null && card.getExpiresOn().isBefore(LocalDate.now(clock))) {
            rejection = ApiException.rule("CARD_EXPIRED");
        }

        CardPayment payment = new CardPayment();
        payment.setOperationId(operationId);
        payment.setCustomerId(card.getCustomerId());
        payment.setCard(card);
        payment.setAccountId(card.getAccountId());
        payment.setAmount(request.amount());
        payment.setCurrency(currency);
        payment.setMerchant(request.merchant());
        payment.setCreatedAt(clock.instant());
        payment.setStatus(rejection == null ? PaymentStatus.PROCESSING : PaymentStatus.REJECTED);
        if (rejection != null) {
            payment.setErrorStatus(rejection.status());
            payment.setRejectReason(rejection.code());
            payment.setErrorMessage(rejection.getMessage());
        }
        // Flush detects a competing key before returning. The proxy commits before Account is called.
        return PaymentResponse.from(payments.saveAndFlush(payment));
    }

    @Transactional
    public CommitResult<PaymentResponse> completePayment(UUID operationId, UUID transactionId) {
        CardPayment payment = payments.findLockedByOperationId(operationId).orElseThrow(ApiException::notFound);
        if (payment.getStatus() != PaymentStatus.PROCESSING) {
            return new CommitResult<>(PaymentResponse.from(payment), false);
        }
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setTransactionId(transactionId);
        return new CommitResult<>(PaymentResponse.from(payments.saveAndFlush(payment)), true);
    }

    @Transactional
    public PaymentResponse rejectPayment(UUID operationId, ApiException refusal) {
        CardPayment payment = payments.findLockedByOperationId(operationId).orElseThrow(ApiException::notFound);
        if (payment.getStatus() == PaymentStatus.PROCESSING) {
            payment.setStatus(PaymentStatus.REJECTED);
            payment.setErrorStatus(refusal.status());
            payment.setRejectReason(refusal.code());
            payment.setErrorMessage(refusal.getMessage());
            payments.saveAndFlush(payment);
        }
        return PaymentResponse.from(payment);
    }
}
