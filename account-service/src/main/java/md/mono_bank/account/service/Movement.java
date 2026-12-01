package md.mono_bank.account.service;

import md.mono_bank.account.client.LimitClient;
import md.mono_bank.account.entity.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Описание одного движения денег: откуда, куда, сколько и что проверить.
 *
 * @param mustOwnSource  клиент, которому обязан принадлежать source (null — не проверять, например системный счёт)
 * @param mustOwnTarget  клиент, которому обязан принадлежать target (null — не проверять)
 * @param limits         лимиты, которые надо проверить (null — без лимитов: пополнение, кредит)
 * @param exchangeRate   курс для обмена (null — валюты должны совпадать)
 */
public record Movement(
        UUID operationId,
        TransactionType type,
        UUID initiatorCustomerId,
        UUID sourceAccountId,
        UUID targetAccountId,
        BigDecimal amount,
        BigDecimal targetAmount,
        BigDecimal exchangeRate,
        String description,
        UUID mustOwnSource,
        UUID mustOwnTarget,
        LimitClient.OperationLimits limits
) {
}
