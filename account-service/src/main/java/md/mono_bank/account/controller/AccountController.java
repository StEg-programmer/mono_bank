package md.mono_bank.account.controller;

import jakarta.validation.Valid;
import md.mono_bank.account.dto.AccountResponse;
import md.mono_bank.account.dto.AmountRequest;
import md.mono_bank.account.dto.OpenAccountRequest;
import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.service.AccountService;
import md.mono_bank.account.service.PaymentService;
import md.mono_bank.common.http.Headers;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Счета. Кто пришёл — из заголовков, которые ставит Gateway. */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accounts;
    private final PaymentService payments;

    public AccountController(AccountService accounts, PaymentService payments) {
        this.accounts = accounts;
        this.payments = payments;
    }

    /** Открыть счёт. Тело: { "currency": "MDL" } */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse open(@RequestHeader(Headers.USER_ID) UUID userId,
                                @RequestHeader(Headers.ROLE) String role,
                                @RequestHeader(Headers.CUSTOMER_ID) UUID customerId,
                                @Valid @RequestBody OpenAccountRequest request) {
        Headers.requireCustomer(role);
        return accounts.open(userId, customerId, request.currency());
    }

    @GetMapping
    public List<AccountResponse> mine(@RequestHeader(Headers.CUSTOMER_ID) UUID customerId) {
        return accounts.myAccounts(customerId);
    }

    /** Клиент видит только свой счёт, сотрудник — любой клиентский. */
    @GetMapping("/{id}")
    public AccountResponse one(@RequestHeader(Headers.ROLE) String role,
                               @RequestHeader(value = Headers.CUSTOMER_ID, required = false) UUID customerId,
                               @PathVariable UUID id) {
        boolean employee = Headers.ROLE_EMPLOYEE.equals(role);
        return accounts.get(id, employee ? null : customerId);
    }

    /**
     * Пополнение — только сотрудник (тестовые деньги из кассы банка).
     * Заголовок Idempotency-Key: случайный UUID; повтор с ним же не пополнит второй раз.
     */
    @PostMapping("/{id}/deposit")
    public ResponseEntity<TransactionResponse> deposit(@RequestHeader(Headers.ROLE) String role,
                                                       @RequestHeader(Headers.USER_ID) UUID employeeId,
                                                       @RequestHeader("Idempotency-Key") UUID key,
                                                       @PathVariable UUID id,
                                                       @Valid @RequestBody AmountRequest request) {
        Headers.requireEmployee(role);
        PaymentService.Result r = payments.deposit(employeeId, key, id, request.amount());
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.transaction());
    }
}
