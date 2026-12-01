package md.mono_bank.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.Caller;
import md.mono_bank.notification.dto.CreateNotificationRequest;
import md.mono_bank.notification.dto.NotificationResponse;
import md.mono_bank.notification.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @Operation(summary = "Persist a notification and schedule one email attempt")
    @PostMapping("/internal/notifications")
    @ResponseStatus(HttpStatus.CREATED)
    public NotificationResponse create(@Valid @RequestBody CreateNotificationRequest request) {
        return NotificationResponse.from(service.create(request));
    }

    @Operation(summary = "List the caller's notifications, newest first")
    @GetMapping("/api/notifications")
    public List<NotificationResponse> list(@RequestHeader("X-Customer-Id") UUID customerId,
            @RequestHeader("X-Role") String role) {
        return service.list(Caller.customer(customerId, role)).stream().map(NotificationResponse::from).toList();
    }

    @Operation(summary = "Mark the caller's notification as read; foreign resources return 404")
    @PatchMapping("/api/notifications/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id,
            @RequestHeader("X-Customer-Id") UUID customerId, @RequestHeader("X-Role") String role) {
        return NotificationResponse.from(service.markRead(id, Caller.customer(customerId, role)));
    }
}
