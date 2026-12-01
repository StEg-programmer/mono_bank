package md.mono_bank.credit.dto;

import java.math.BigDecimal;
import java.util.UUID;
import md.mono_bank.credit.entity.CreditProduct;

public record ProductResponse(
        UUID id,
        String code,
        String name,
        BigDecimal annualRate,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        int minTerm,
        int maxTerm,
        boolean active) {
    public static ProductResponse from(CreditProduct entity) {
        return new ProductResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getAnnualRate(),
                entity.getMinAmount(),
                entity.getMaxAmount(),
                entity.getMinTerm(),
                entity.getMaxTerm(),
                entity.isActive());
    }
}
