package md.mono_bank.credit.dto;

import java.util.List;
import java.util.UUID;

public record CreditAdmissionRequest(
        UUID customerId,
        String accountCurrency,
        Boolean accountOwnedByCustomer,
        Boolean limitAllowed,
        List<String> limitReasons) {
}
