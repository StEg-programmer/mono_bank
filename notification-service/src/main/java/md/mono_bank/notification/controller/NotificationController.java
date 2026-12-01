package md.mono_bank.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.notification.dto.CreateNotificationRequest;
import md.mono_bank.notification.entity.Notification;
import md.mono_bank.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @Operation(summary = "Persist a notification and schedule one email attempt")
    @PostMapping("/internal/notifications")
    public ResponseEntity<Notification> create(@Valid @RequestBody CreateNotificationRequest request) {
        return ResponseEntity.status(201).body(service.create(request));
    }

    @Operation(summary = "List the caller's notifications, newest first")
    @GetMapping("/api/notifications")
    public List<Notification> list(@RequestHeader("X-Customer-Id") UUID customerId) {
        return service.list(customerId);
    }

    @Operation(summary = "Mark the caller's notification as read; foreign resources return 404")
    @PatchMapping("/api/notifications/{id}/read")
    public Notification markRead(@PathVariable UUID id,
            @RequestHeader("X-Customer-Id") UUID customerId) {
        return service.markRead(id, customerId);
    }
}
