package md.mono_bank.limit.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.limit.dto.CalculationResponse;
import md.mono_bank.limit.dto.CreditCheckRequest;
import md.mono_bank.limit.dto.CreditDecisionResponse;
import md.mono_bank.limit.dto.CreditPolicyRequest;
import md.mono_bank.limit.dto.CreditPolicyResponse;
import md.mono_bank.limit.dto.CustomerFinancialProfile;
import md.mono_bank.limit.dto.OperationLimitRequest;
import md.mono_bank.limit.dto.OperationLimitResponse;
import md.mono_bank.limit.entity.CreditPolicy;
import md.mono_bank.limit.entity.LimitCalculation;
import md.mono_bank.limit.entity.OperationLimit;
import md.mono_bank.limit.repository.CreditPolicyRepository;
import md.mono_bank.limit.repository.LimitCalculationRepository;
import md.mono_bank.limit.repository.OperationLimitRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LimitTransactions {
    private final OperationLimitRepository limits;
    private final CreditPolicyRepository policies;
    private final LimitCalculationRepository calculations;
    private final Clock clock;

    public LimitTransactions(OperationLimitRepository limits, CreditPolicyRepository policies,
            LimitCalculationRepository calculations, Clock clock) {
        this.limits = limits;
        this.policies = policies;
        this.calculations = calculations;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<OperationLimitResponse> operations() {
        return limits.findAllByOrderByCurrencyAsc().stream().map(OperationLimitResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public OperationLimitResponse operation(String currency) {
        return OperationLimitResponse.from(limits.findById(currency).orElseThrow(ApiException::notFound));
    }

    @Transactional
    public OperationLimitResponse updateOperation(String currency, OperationLimitRequest request) {
        if (request.dailyLimit().compareTo(request.singleLimit()) < 0) {
            throw new IllegalArgumentException("dailyLimit must not be less than singleLimit");
        }
        OperationLimit limit = limits.findById(currency).orElseThrow(ApiException::notFound);
        limit.setSingleLimit(request.singleLimit());
        limit.setDailyLimit(request.dailyLimit());
        return OperationLimitResponse.from(limits.saveAndFlush(limit));
    }

    @Transactional(readOnly = true)
    public CreditPolicyResponse policy() {
        return CreditPolicyResponse.from(requiredPolicy());
    }

    @Transactional
    public CreditPolicyResponse updatePolicy(CreditPolicyRequest request) {
        if (request.maxAge() < request.minAge()) {
            throw new IllegalArgumentException("maxAge must not be less than minAge");
        }
        CreditPolicy policy = requiredPolicy();
        policy.setMinAge(request.minAge());
        policy.setMaxAge(request.maxAge());
        policy.setMinIncome(request.minIncome());
        policy.setIncomeMultiplier(request.incomeMultiplier());
        policy.setMaxAmount(request.maxAmount());
        policy.setMaxPaymentShare(request.maxPaymentShare());
        return CreditPolicyResponse.from(policies.saveAndFlush(policy));
    }

    @Transactional
    public CreditDecisionResponse calculateAndRecord(CreditCheckRequest request, CustomerFinancialProfile profile) {
        CreditPolicyResponse policy = CreditPolicyResponse.from(requiredPolicy());
        int age = Period.between(profile.birthDate(), LocalDate.now(clock)).getYears();
        CreditDecisionResponse decision = CreditEligibility.calculate(policy, request, profile.monthlyIncome(),
                age, profile.employmentStatus());
        LimitCalculation calculation = new LimitCalculation();
        calculation.setCustomerId(request.customerId());
        calculation.setAmount(request.amount());
        calculation.setTermMonths(request.termMonths());
        calculation.setAnnualRate(request.annualRate());
        calculation.setMonthlyIncome(profile.monthlyIncome());
        calculation.setAge(age);
        calculation.setEmploymentStatus(profile.employmentStatus());
        calculation.setMaxAmount(decision.maxAmount());
        calculation.setMonthlyPayment(decision.monthlyPayment());
        calculation.setAllowed(decision.allowed());
        calculation.setReasons(String.join(",", decision.reasons()));
        calculation.setCreatedAt(clock.instant());
        calculations.saveAndFlush(calculation);
        return decision;
    }

    @Transactional(readOnly = true)
    public List<CalculationResponse> history(UUID customerId, int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("limit must be 1..100");
        }
        var page = PageRequest.of(0, limit);
        List<LimitCalculation> records = customerId == null
                ? calculations.findAllByOrderByCreatedAtDesc(page)
                : calculations.findByCustomerIdOrderByCreatedAtDesc(customerId, page);
        return records.stream().map(CalculationResponse::from).toList();
    }

    private CreditPolicy requiredPolicy() {
        return policies.findById(1).orElseThrow(() -> new IllegalStateException("Credit policy is missing"));
    }
}
