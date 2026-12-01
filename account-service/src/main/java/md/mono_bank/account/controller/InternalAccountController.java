package md.mono_bank.account.controller;

import jakarta.validation.Valid;
import md.mono_bank.account.dto.AccountResponse;
import md.mono_bank.account.dto.InternalOperationRequest;
import md.mono_bank.account.dto.StatementResponse;
import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.service.AccountService;
import md.mono_bank.account.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/** Внутренний API для Card, Credit и Document. Gateway сюда не пускает. */
@RestController
@RequestMapping("/internal/accounts")
public class InternalAccountController {

    private final AccountService accounts;
    private final PaymentService payments;

    public InternalAccountController(AccountService accounts, PaymentService payments) {
        this.accounts = accounts;
        this.payments = payments;
    }

    /** Счёт: владелец (customerId), валюта, статус. */
    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable UUID id) {
        return accounts.getInternal(id);
    }

    /** Выписка для Document. Даты включительно, период не больше 31 дня. */
    @GetMapping("/{id}/statement")
    public StatementResponse statement(@PathVariable UUID id,
                                       @RequestParam LocalDate from,
                                       @RequestParam LocalDate to) {
        return accounts.statement(id, from, to);
    }

    /**
     * Подвинуть деньги по просьбе Card/Credit.
     * 201 — выполнено сейчас; 200 — повтор, та же операция; 409 — ключ с другими параметрами;
     * 422 — бизнес-отказ (мало денег, лимит, счёт заблокирован), деньги точно не двигались.
     */
    @PostMapping("/operations")
    public ResponseEntity<TransactionResponse> operation(@Valid @RequestBody InternalOperationRequest request) {
        PaymentService.Result r = payments.internalOperation(request);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.transaction());
    }
}
