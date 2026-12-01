package md.mono_bank.limit.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.Events;
import md.mono_bank.limit.client.CustomerClient;
import md.mono_bank.limit.dto.CalculationResponse;
import md.mono_bank.limit.dto.CreditCheckRequest;
import md.mono_bank.limit.dto.CreditDecisionResponse;
import md.mono_bank.limit.dto.CreditPolicyRequest;
import md.mono_bank.limit.dto.CreditPolicyResponse;
import md.mono_bank.limit.dto.CustomerFinancialProfile;
import md.mono_bank.limit.dto.OperationLimitRequest;
import md.mono_bank.limit.dto.OperationLimitResponse;
import org.springframework.stereotype.Service;

@Service
public class LimitService {
    private final LimitTransactions transactions;
    private final CustomerClient customers;
    private final Events events;

    public LimitService(LimitTransactions transactions, CustomerClient customers, Events events) {
        this.transactions = transactions;
        this.customers = customers;
        this.events = events;
    }

    public List<OperationLimitResponse> operations() {
        return transactions.operations();
    }

    public OperationLimitResponse operation(String currency) {
        return transactions.operation(currency);
    }

    public OperationLimitResponse updateOperation(String currency, OperationLimitRequest request, UUID userId) {
        OperationLimitResponse result = transactions.updateOperation(currency, request);
        events.audit(userId, null, "OPERATION_LIMIT_UPDATED", null,
                Map.of("currency", result.currency(), "singleLimit", result.singleLimit(), "dailyLimit", result.dailyLimit()));
        return result;
    }

    public CreditPolicyResponse policy() {
        return transactions.policy();
    }

    public CreditPolicyResponse updatePolicy(CreditPolicyRequest request, UUID userId) {
        CreditPolicyResponse result = transactions.updatePolicy(request);
        events.audit(userId, null, "CREDIT_POLICY_UPDATED", null,
                Map.of("minAge", result.minAge(), "maxAge", result.maxAge(), "maxAmount", result.maxAmount()));
        return result;
    }

    public CreditDecisionResponse check(CreditCheckRequest request) {
        CustomerFinancialProfile profile = customers.getFinancialProfile(request.customerId());
        return transactions.calculateAndRecord(request, profile);
    }

    public List<CalculationResponse> history(UUID customerId, int limit) {
        return transactions.history(customerId, limit);
    }
}
