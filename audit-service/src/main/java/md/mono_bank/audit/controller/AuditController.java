package md.mono_bank.audit.controller;

import md.mono_bank.audit.dto.AuditEventResponse;
import md.mono_bank.audit.dto.PageResponse;
import md.mono_bank.audit.service.AuditService;
import md.mono_bank.common.http.Headers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/** Журнал смотрит только сотрудник. Пример: GET /api/audit?action=TRANSFER_COMPLETED&page=0&size=20 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AuditEventResponse> search(@RequestHeader(Headers.ROLE) String role,
                                                   @RequestParam(required = false) String action,
                                                   @RequestParam(required = false) UUID customerId,
                                                   @RequestParam(required = false) Instant from,
                                                   @RequestParam(required = false) Instant to,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        Headers.requireEmployee(role);
        return service.search(action, customerId, from, to, page, size);
    }
}
