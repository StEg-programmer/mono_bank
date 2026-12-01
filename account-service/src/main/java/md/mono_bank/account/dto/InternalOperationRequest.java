package md.mono_bank.account.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import md.mono_bank.account.entity.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Запрос Card/Credit подвинуть деньги. operationId они сохраняют у себя ДО вызова,
 * чтобы при повторе прислать тот же. Системный счёт выбирает Account сам.
 */
public record InternalOperationRequest(
        @NotNull UUID operationId,
        @NotNull TransactionType type,            // CARD_PAYMENT, LOAN_DISBURSEMENT, LOAN_REPAYMENT
        @NotNull UUID customerId,
        @NotNull UUID accountId,                  // счёт клиента
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount
) {
}
