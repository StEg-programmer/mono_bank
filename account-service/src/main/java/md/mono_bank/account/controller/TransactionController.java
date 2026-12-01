package md.mono_bank.account.controller;

import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.service.AccountService;
import md.mono_bank.common.http.Headers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** История операций. Пример: GET /api/transactions?accountId=...&from=2026-12-01&to=2026-12-31 */
@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final AccountService accounts;

    public TransactionController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<TransactionResponse> history(@RequestHeader(Headers.ROLE) String role,
                                             @RequestHeader(value = Headers.CUSTOMER_ID, required = false) UUID customerId,
                                             @RequestParam UUID accountId,
                                             @RequestParam(required = false) LocalDate from,
                                             @RequestParam(required = false) LocalDate to) {
        boolean employee = Headers.ROLE_EMPLOYEE.equals(role);
        return accounts.history(accountId, employee ? null : customerId, from, to);
    }
}
