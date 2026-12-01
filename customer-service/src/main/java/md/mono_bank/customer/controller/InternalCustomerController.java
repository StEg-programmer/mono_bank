package md.mono_bank.customer.controller;

import jakarta.validation.Valid;
import md.mono_bank.customer.dto.CreateCustomerRequest;
import md.mono_bank.customer.dto.CustomerResponse;
import md.mono_bank.customer.service.CustomerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Внутренний API: только для других сервисов, Gateway сюда не пускает. */
@RestController
@RequestMapping("/internal/customers")
public class InternalCustomerController {

    private final CustomerService service;

    public InternalCustomerController(CustomerService service) {
        this.service = service;
    }

    /** Auth при регистрации. 201 — создан сейчас, 200 — уже был (повтор с тем же userId). */
    @PostMapping
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CreateCustomerRequest request) {
        CustomerService.CreateResult result = service.create(request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.customer());
    }

    /** Validation, Limit, Document, Notification: статус, верификация, доход, дата рождения, email. */
    @GetMapping("/{id}")
    public CustomerResponse get(@PathVariable UUID id) {
        return service.getById(id);
    }
}
