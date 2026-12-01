package md.mono_bank.credit.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.Caller;
import md.mono_bank.credit.dto.ApplicationResponse;
import md.mono_bank.credit.dto.ApplyRequest;
import md.mono_bank.credit.dto.LoanDetailsResponse;
import md.mono_bank.credit.dto.LoanResponse;
import md.mono_bank.credit.dto.ProductRequest;
import md.mono_bank.credit.dto.ProductResponse;
import md.mono_bank.credit.dto.RejectRequest;
import md.mono_bank.credit.dto.RepaymentRequest;
import md.mono_bank.credit.dto.RepaymentResponse;
import md.mono_bank.credit.dto.ScheduleResponse;
import md.mono_bank.credit.service.CreditService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CreditController {
    private final CreditService service;

    public CreditController(CreditService service) {
        this.service = service;
    }

    @GetMapping("/api/credits/products")
    public List<ProductResponse> products() {
        return service.products();
    }

    @PostMapping("/api/credits/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse createProduct(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader("X-Role") String role,
            @Valid @RequestBody ProductRequest request) {
        Caller.employee(role);
        return service.saveProduct(null, request, userId);
    }

    @PutMapping("/api/credits/products/{id}")
    public ProductResponse updateProduct(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader("X-Role") String role,
            @Valid @RequestBody ProductRequest request) {
        Caller.employee(role);
        return service.saveProduct(id, request, userId);
    }

    @PostMapping("/api/credits/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse apply(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role, @Valid @RequestBody ApplyRequest request) {
        return service.apply(Caller.customer(customerId, role), request, userId);
    }

    @GetMapping("/api/credits/applications")
    public List<ApplicationResponse> applications(@RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role) {
        Caller.knownRole(role);
        return service.applications("EMPLOYEE".equals(role) ? null : Caller.customer(customerId, role));
    }

    @PostMapping("/api/credits/applications/{id}/approve")
    public LoanResponse approve(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader("X-Role") String role) {
        Caller.employee(role);
        return service.approve(id, userId);
    }

    @PostMapping("/api/credits/applications/{id}/reject")
    public ApplicationResponse reject(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader("X-Role") String role,
            @Valid @RequestBody RejectRequest request) {
        Caller.employee(role);
        return service.reject(id, request.reason(), userId);
    }

    @GetMapping("/api/credits/loans")
    public List<LoanResponse> loans(@RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role,
            @RequestParam(value = "customerId", required = false) UUID targetCustomerId) {
        return service.loans(Caller.listCustomer(customerId, role, targetCustomerId));
    }

    @GetMapping("/api/credits/loans/{id}/schedule")
    public List<ScheduleResponse> schedule(@PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role) {
        return service.schedule(id, Caller.readCustomer(customerId, role));
    }

    @GetMapping("/api/credits/loans/{id}/repayments")
    public List<RepaymentResponse> repayments(@PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role) {
        return service.repayments(id, Caller.readCustomer(customerId, role));
    }

    @PostMapping("/api/credits/loans/{id}/repayments")
    public RepaymentResponse repay(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role, @RequestHeader("Idempotency-Key") UUID operationId,
            @Valid @RequestBody RepaymentRequest request) {
        return service.repay(Caller.customer(customerId, role), id, operationId, request.sourceAccountId(), userId);
    }

    @GetMapping("/internal/credits/loans/{id}")
    public LoanDetailsResponse details(@PathVariable UUID id) {
        return service.details(id);
    }
}
