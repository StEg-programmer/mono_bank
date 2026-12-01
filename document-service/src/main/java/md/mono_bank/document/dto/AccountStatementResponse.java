package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountStatementResponse(
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        List<StatementEntryResponse> transactions) {
}
