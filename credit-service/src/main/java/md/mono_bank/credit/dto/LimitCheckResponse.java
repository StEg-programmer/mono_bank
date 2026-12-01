package md.mono_bank.credit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LimitCheckResponse(
        Boolean allowed,
        BigDecimal maxAmount,
        BigDecimal monthlyPayment,
        List<String> reasons) {
}
