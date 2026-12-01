package md.mono_bank.validation.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import md.mono_bank.validation.client.CustomerClient;
import md.mono_bank.validation.dto.AdmissionResponse;
import md.mono_bank.validation.dto.CardAdmissionRequest;
import md.mono_bank.validation.dto.CreditAdmissionRequest;
import md.mono_bank.validation.dto.CustomerCreditProfile;
import md.mono_bank.validation.dto.TransferAdmissionRequest;
import org.springframework.stereotype.Service;

@Service
public class AdmissionService {
    private final CustomerClient customers;
    private final Clock clock;

    public AdmissionService(CustomerClient customers, Clock clock) {
        this.customers = customers;
        this.clock = clock;
    }

    public AdmissionResponse transfer(TransferAdmissionRequest request) {
        return decision(customerReasons(customers.getStatus(request.customerId()).status()));
    }

    public AdmissionResponse card(CardAdmissionRequest request) {
        List<String> reasons = customerReasons(customers.getStatus(request.customerId()).status());
        if (!"ACTIVE".equals(request.cardStatus())) {
            reasons.add("CARD_BLOCKED");
        }
        if (request.cardExpiresOn().isBefore(LocalDate.now(clock))) {
            reasons.add("CARD_EXPIRED");
        }
        if (!"ACTIVE".equals(request.accountStatus())) {
            reasons.add("ACCOUNT_BLOCKED");
        }
        if (!Set.of("MDL", "EUR", "USD").contains(request.currency())) {
            reasons.add("UNSUPPORTED_CURRENCY");
        }
        if (request.amount().signum() <= 0) {
            reasons.add("AMOUNT_NOT_POSITIVE");
        }
        return decision(reasons);
    }

    public AdmissionResponse credit(CreditAdmissionRequest request) {
        CustomerCreditProfile customer = customers.getCreditProfile(request.customerId());
        List<String> reasons = customerReasons(customer.status());
        if (!"VERIFIED".equals(customer.verificationStatus())) {
            reasons.add("CUSTOMER_UNVERIFIED");
        }
        if (!request.accountOwnedByCustomer()) {
            reasons.add("ACCOUNT_NOT_OWNED");
        }
        if (!"MDL".equals(request.accountCurrency())) {
            reasons.add("ACCOUNT_CURRENCY_NOT_MDL");
        }
        if (!request.limitAllowed()) {
            if (request.limitReasons().isEmpty()) {
                reasons.add("CREDIT_LIMIT_REJECTED");
            } else {
                reasons.addAll(request.limitReasons());
            }
        }
        return decision(reasons);
    }

    private List<String> customerReasons(String status) {
        List<String> reasons = new ArrayList<>();
        if (!"ACTIVE".equals(status)) {
            reasons.add("CUSTOMER_BLOCKED");
        }
        return reasons;
    }

    private AdmissionResponse decision(List<String> reasons) {
        return new AdmissionResponse(reasons.isEmpty(), List.copyOf(reasons));
    }
}
