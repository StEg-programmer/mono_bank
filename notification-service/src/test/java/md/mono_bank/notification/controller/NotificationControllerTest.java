package md.mono_bank.notification.controller;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.notification.controller.NotificationExceptionHandler;
import md.mono_bank.notification.entity.*;
import md.mono_bank.notification.repository.NotificationRepository;
import md.mono_bank.notification.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(NotificationController.class)
@Import({NotificationService.class, NotificationExceptionHandler.class})
class NotificationControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean NotificationRepository repository;
    @MockitoBean EmailDeliveryService delivery;
    final UUID customer = UUID.randomUUID();
    final UUID id = UUID.randomUUID();

    @Test
    void createReturns201WithPendingSnapshot() throws Exception {
        when(repository.insert(any())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(post("/internal/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.customerId").value(customer.toString()))
                .andExpect(jsonPath("$.type").value("WELCOME"))
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.emailStatus").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void listUsesOnlyHeaderCustomer() throws Exception {
        var own = new Notification(id, customer, NotificationType.WELCOME,
                "Title", "Text", false, EmailStatus.SENT, Instant.now());
        when(repository.findByCustomerId(customer)).thenReturn(List.of(own));
        mvc.perform(get("/api/notifications").header("X-Customer-Id", customer).header("X-Role", "CUSTOMER")
                .param("customerId", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customerId").value(customer.toString()));
        verify(repository).findByCustomerId(customer);
    }

    @Test
    void markReadReturnsUpdatedOwnedNotification() throws Exception {
        var own = new Notification(id, customer, NotificationType.WELCOME,
                "Title", "Text", true, EmailStatus.SENT, Instant.now());
        when(repository.markRead(id, customer)).thenReturn(Optional.of(own));
        mvc.perform(patch("/api/notifications/{id}/read", id)
                .header("X-Customer-Id", customer).header("X-Role", "CUSTOMER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.emailStatus").value("SENT"));
    }

    @Test
    void missingAndForeignNotificationsShare404Shape() throws Exception {
        when(repository.markRead(id, customer)).thenReturn(Optional.empty());
        mvc.perform(patch("/api/notifications/{id}/read", id)
                .header("X-Customer-Id", customer).header("X-Role", "CUSTOMER"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Notification not found"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "{\"customerId\":\"not-a-uuid\"}",
        "{\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"type\":\"UNKNOWN\",\"title\":\"t\",\"text\":\"x\"}",
        "{\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"type\":\"WELCOME\",\"title\":\" \",\"text\":\"x\"}"})
    void invalidBodyReturnsConsistent400WithoutSaving(String body) throws Exception {
        mvc.perform(post("/internal/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
        verifyNoInteractions(repository, delivery);
    }

    @Test
    void rejectsOversizedAndMultilineTitlesAndOversizedText() throws Exception {
        for (String body : List.of(validBody().replace("Title", "x".repeat(201)),
                validBody().replace("Title", "line\\nline"),
                validBody().replace("Text", "x".repeat(10001)))) {
            mvc.perform(post("/internal/notifications").contentType(MediaType.APPLICATION_JSON)
                    .content(body)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        verifyNoInteractions(repository, delivery);
    }

    @Test
    void rejectsMissingOrMalformedCustomerHeaderAndMalformedResourceId() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/api/notifications").header("X-Customer-Id", "invalid"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/notifications/invalid/read").header("X-Customer-Id", customer).header("X-Role", "CUSTOMER"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository, delivery);
    }

    @Test
    void failedStorageReturns503AndDoesNotStartEmail() throws Exception {
        when(repository.insert(any())).thenThrow(new DataAccessResourceFailureException("offline"));
        mvc.perform(post("/internal/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(validBody())).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        verifyNoInteractions(delivery);
    }

    private String validBody() {
        return "{\"customerId\":\"" + customer + "\",\"type\":\"WELCOME\","
                + "\"title\":\"Title\",\"text\":\"Text\"}";
    }
}
