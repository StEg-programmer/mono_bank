package md.mono_bank.limit.dto;

import java.math.BigDecimal;
import md.mono_bank.limit.entity.OperationLimit;

public record OperationLimitResponse(
        String currency,
        BigDecimal singleLimit,
        BigDecimal dailyLimit) {
    public static OperationLimitResponse from(OperationLimit entity) {
        return new OperationLimitResponse(
                entity.getCurrency(),
                entity.getSingleLimit(),
                entity.getDailyLimit());
    }
}
