package md.mono_bank.common.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountOperationRequest(
        UUID operationId,
        String type,
        UUID customerId,
        UUID accountId,
        BigDecimal amount) {
}
