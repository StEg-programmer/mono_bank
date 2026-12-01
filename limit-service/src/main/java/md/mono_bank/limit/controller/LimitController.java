package md.mono_bank.limit.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.Caller;
import md.mono_bank.limit.dto.CalculationResponse;
import md.mono_bank.limit.dto.CreditCheckRequest;
import md.mono_bank.limit.dto.CreditDecisionResponse;
import md.mono_bank.limit.dto.CreditPolicyRequest;
import md.mono_bank.limit.dto.CreditPolicyResponse;
import md.mono_bank.limit.dto.OperationLimitRequest;
import md.mono_bank.limit.dto.OperationLimitResponse;
import md.mono_bank.limit.service.LimitService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LimitController {
    private final LimitService service;

    public LimitController(LimitService service) {
        this.service = service;
    }

    @GetMapping("/api/limits/operations")
    public List<OperationLimitResponse> operations() {
        return service.operations();
    }

    @GetMapping("/internal/limits/operations")
    public OperationLimitResponse operation(@RequestParam String currency) {
        return service.operation(currency);
    }

    @PutMapping("/api/limits/operations/{currency}")
    public OperationLimitResponse updateOperation(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader("X-Role") String role,
            @PathVariable String currency, @Valid @RequestBody OperationLimitRequest request) {
        Caller.employee(role);
        return service.updateOperation(currency, request, userId);
    }

    @GetMapping("/api/limits/credit-policy")
    public CreditPolicyResponse policy(@RequestHeader("X-Role") String role) {
        Caller.employee(role);
        return service.policy();
    }

    @PutMapping("/api/limits/credit-policy")
    public CreditPolicyResponse updatePolicy(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader("X-Role") String role,
            @Valid @RequestBody CreditPolicyRequest request) {
        Caller.employee(role);
        return service.updatePolicy(request, userId);
    }

    @PostMapping("/internal/limits/credit-check")
    public CreditDecisionResponse check(@Valid @RequestBody CreditCheckRequest request) {
        return service.check(request);
    }

    @GetMapping("/api/limits/calculations")
    public List<CalculationResponse> history(@RequestHeader("X-Role") String role,
            @RequestParam(required = false) UUID customerId, @RequestParam(defaultValue = "20") int limit) {
        Caller.employee(role);
        return service.history(customerId, limit);
    }
}
