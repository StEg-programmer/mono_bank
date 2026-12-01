package md.mono_bank.account.controller;

import jakarta.validation.Valid;
import md.mono_bank.account.dto.ExchangeRequest;
import md.mono_bank.account.dto.TransactionResponse;
import md.mono_bank.account.dto.TransferRequest;
import md.mono_bank.account.service.PaymentService;
import md.mono_bank.common.http.Headers;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Переводы и обмен. Обязателен заголовок Idempotency-Key (случайный UUID).
 * Первый раз → 201, повтор с тем же ключом → 200 и та же операция, деньги второй раз не двигаются.
 */
@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final PaymentService payments;

    public TransferController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping
    public ResponseEntity<TransactionResponse> transfer(@RequestHeader(Headers.USER_ID) UUID userId,
                                                        @RequestHeader(Headers.ROLE) String role,
                                                        @RequestHeader(Headers.CUSTOMER_ID) UUID customerId,
                                                        @RequestHeader("Idempotency-Key") UUID key,
                                                        @Valid @RequestBody TransferRequest request) {
        Headers.requireCustomer(role);
        return respond(payments.transfer(userId, customerId, key, request));
    }

    @PostMapping("/exchange")
    public ResponseEntity<TransactionResponse> exchange(@RequestHeader(Headers.USER_ID) UUID userId,
                                                        @RequestHeader(Headers.ROLE) String role,
                                                        @RequestHeader(Headers.CUSTOMER_ID) UUID customerId,
                                                        @RequestHeader("Idempotency-Key") UUID key,
                                                        @Valid @RequestBody ExchangeRequest request) {
        Headers.requireCustomer(role);
        return respond(payments.exchange(userId, customerId, key, request));
    }

    private static ResponseEntity<TransactionResponse> respond(PaymentService.Result r) {
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.transaction());
    }
}
