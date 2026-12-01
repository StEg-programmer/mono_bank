package md.mono_bank.card.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.mono_bank.card.entity.Card;
import md.mono_bank.card.entity.CardStatus;

public record CardResponse(
        UUID id,
        UUID customerId,
        UUID accountId,
        String cardNumber,
        String last4,
        String holderName,
        CardStatus status,
        LocalDate expiresOn,
        Instant createdAt) {
    public static CardResponse from(Card entity) {
        return new CardResponse(
                entity.getId(),
                entity.getCustomerId(),
                entity.getAccountId(),
                entity.getCardNumber(),
                entity.getLast4(),
                entity.getHolderName(),
                entity.getStatus(),
                entity.getExpiresOn(),
                entity.getCreatedAt());
    }
}
