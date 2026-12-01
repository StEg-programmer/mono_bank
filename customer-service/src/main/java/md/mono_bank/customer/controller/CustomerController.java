package md.mono_bank.customer.controller;

import jakarta.validation.Valid;
import md.mono_bank.common.http.Headers;
import md.mono_bank.customer.dto.ChangeStatusRequest;
import md.mono_bank.customer.dto.CustomerResponse;
import md.mono_bank.customer.dto.FinancialProfileRequest;
import md.mono_bank.customer.dto.UpdateProfileRequest;
import md.mono_bank.customer.service.CustomerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Публичный API (через Gateway). Кто пришёл — берём из заголовков X-Customer-Id, X-User-Id, X-Role,
 * которые ставит Gateway. customerId из тела запроса НЕ берём никогда.
 */
@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    // ---------- клиент ----------

    @GetMapping("/me")
    public CustomerResponse me(@RequestHeader(Headers.CUSTOMER_ID) UUID customerId) {
        return service.getById(customerId);
    }

    @PatchMapping("/me")
    public CustomerResponse updateMe(@RequestHeader(Headers.CUSTOMER_ID) UUID customerId,
                                     @Valid @RequestBody UpdateProfileRequest request) {
        return service.updateProfile(customerId, request);
    }

    // ---------- сотрудник ----------

    @GetMapping
    public List<CustomerResponse> all(@RequestHeader(Headers.ROLE) String role) {
        Headers.requireEmployee(role);
        return service.getAll();
    }

    @GetMapping("/{id}")
    public CustomerResponse byId(@RequestHeader(Headers.ROLE) String role, @PathVariable UUID id) {
        Headers.requireEmployee(role);
        return service.getById(id);
    }

    @PatchMapping("/{id}/verify")
    public CustomerResponse verify(@RequestHeader(Headers.ROLE) String role,
                                   @RequestHeader(Headers.USER_ID) UUID employeeId,
                                   @PathVariable UUID id) {
        Headers.requireEmployee(role);
        return service.verify(id, employeeId);
    }

    @PatchMapping("/{id}/financial")
    public CustomerResponse financial(@RequestHeader(Headers.ROLE) String role,
                                      @RequestHeader(Headers.USER_ID) UUID employeeId,
                                      @PathVariable UUID id,
                                      @Valid @RequestBody FinancialProfileRequest request) {
        Headers.requireEmployee(role);
        return service.updateFinancial(id, request, employeeId);
    }

    @PatchMapping("/{id}/status")
    public CustomerResponse status(@RequestHeader(Headers.ROLE) String role,
                                   @RequestHeader(Headers.USER_ID) UUID employeeId,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody ChangeStatusRequest request) {
        Headers.requireEmployee(role);
        return service.changeStatus(id, request.status(), employeeId);
    }
}
