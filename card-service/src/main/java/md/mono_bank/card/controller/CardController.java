package md.mono_bank.card.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.card.dto.CardResponse;
import md.mono_bank.card.dto.IssueCardRequest;
import md.mono_bank.card.dto.PaymentRequest;
import md.mono_bank.card.dto.PaymentResponse;
import md.mono_bank.card.service.CardService;
import md.mono_bank.common.Caller;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cards")
public class CardController {
    private final CardService service;

    public CardController(CardService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CardResponse issue(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role, @Valid @RequestBody IssueCardRequest request) {
        return service.issue(Caller.customer(customerId, role), request.accountId(), userId);
    }

    @GetMapping
    public List<CardResponse> list(@RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role,
            @RequestParam(value = "customerId", required = false) UUID targetCustomerId) {
        return service.list(Caller.listCustomer(customerId, role, targetCustomerId));
    }

    @PatchMapping("/{id}/block")
    public CardResponse block(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role) {
        return service.block(id, Caller.customer(customerId, role), userId);
    }

    @PatchMapping("/{id}/unblock")
    public CardResponse unblock(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader("X-Role") String role) {
        Caller.employee(role);
        return service.unblock(id, userId);
    }

    @PostMapping("/{id}/payments")
    public PaymentResponse pay(@RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role, @RequestHeader("Idempotency-Key") UUID operationId,
            @Valid @RequestBody PaymentRequest request) {
        return service.pay(Caller.customer(customerId, role), id, operationId, request, userId);
    }

    @GetMapping("/{id}/payments")
    public List<PaymentResponse> history(@PathVariable UUID id, @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role) {
        return service.history(id, Caller.readCustomer(customerId, role));
    }
}
