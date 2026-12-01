package md.mono_bank.document.entity;

import java.math.BigDecimal;
import java.util.List;

public record StatementSnapshot(
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        List<StatementEntry> transactions) {
}
