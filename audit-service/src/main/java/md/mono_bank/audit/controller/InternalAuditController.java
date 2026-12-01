package md.mono_bank.audit.controller;

import jakarta.validation.Valid;
import md.mono_bank.audit.dto.AuditEventRequest;
import md.mono_bank.audit.service.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Все бизнес-сервисы пишут сюда события через AuditClient. */
@RestController
@RequestMapping("/internal/audit")
public class InternalAuditController {

    private final AuditService service;

    public InternalAuditController(AuditService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> save(@Valid @RequestBody AuditEventRequest request) {
        return Map.of("id", service.save(request));
    }
}
