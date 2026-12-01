package md.mono_bank.account.dto;

import md.mono_bank.account.entity.Account;
import md.mono_bank.account.entity.AccountStatus;
import md.mono_bank.account.entity.AccountType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Счёт. Его же отдаём внутренним сервисам (Card, Credit, Document): владелец, валюта, статус. */
public record AccountResponse(
        UUID id,
        UUID customerId,
        String accountNumber,
        String currency,
        BigDecimal balance,
        AccountType type,
        AccountStatus status,
        Instant createdAt
) {
    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getCustomerId(), a.getAccountNumber(), a.getCurrency(),
                a.getBalance(), a.getType(), a.getStatus(), a.getCreatedAt());
    }
}
