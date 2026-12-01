package md.mono_bank.notification.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.notification.dto.CreateNotificationRequest;
import md.mono_bank.notification.entity.EmailStatus;
import md.mono_bank.notification.entity.Notification;
import md.mono_bank.notification.entity.NotificationType;
import md.mono_bank.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock NotificationRepository repository;
    @Mock EmailDeliveryService delivery;
    NotificationService service;
    final UUID customer = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, delivery);
    }

    @Test
    void savesPendingNotificationBeforeSchedulingDelivery() {
        when(repository.insert(any())).thenAnswer(call -> call.getArgument(0));
        Notification saved = service.create(new CreateNotificationRequest(
                customer, NotificationType.WELCOME, "Welcome", "Hello"));
        assertThat(saved.id()).isNotNull();
        assertThat(saved.createdAt()).isNotNull();
        assertThat(saved.customerId()).isEqualTo(customer);
        assertThat(saved.read()).isFalse();
        assertThat(saved.emailStatus()).isEqualTo(EmailStatus.PENDING);
        var order = inOrder(repository, delivery);
        order.verify(repository).insert(saved);
        order.verify(delivery).deliver(saved);
    }

    @Test
    void neverStartsDeliveryIfInsertFails() {
        when(repository.insert(any())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertThatThrownBy(() -> service.create(new CreateNotificationRequest(
                customer, NotificationType.WELCOME, "Title", "Text")))
                .isInstanceOf(DataAccessResourceFailureException.class);
        verifyNoInteractions(delivery);
    }

    @Test
    void executorRejectionDoesNotFailTheAcceptedCreation() {
        when(repository.insert(any())).thenAnswer(call -> call.getArgument(0));
        doThrow(new TaskRejectedException("full")).when(delivery).deliver(any());
        Notification saved = service.create(new CreateNotificationRequest(
                customer, NotificationType.TRANSFER, "Title", "Text"));
        verify(delivery).recordStatus(saved.id(), EmailStatus.FAILED);
        assertThat(saved.emailStatus()).isEqualTo(EmailStatus.PENDING);
    }

    @Test
    void listsOnlyByTheCallerId() {
        Notification own = notification(true);
        when(repository.findByCustomerId(customer)).thenReturn(List.of(own));
        assertThat(service.list(customer)).containsExactly(own);
        verify(repository).findByCustomerId(customer);
        verifyNoInteractions(delivery);
    }

    @Test
    void markingReadUsesBothResourceAndCallerIds() {
        Notification marked = notification(true);
        when(repository.markRead(marked.id(), customer)).thenReturn(Optional.of(marked));
        assertThat(service.markRead(marked.id(), customer)).isEqualTo(marked);
        verify(repository).markRead(marked.id(), customer);
    }

    @Test
    void missingOrForeignNotificationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.markRead(id, customer)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markRead(id, customer))
                .isInstanceOf(NotificationNotFoundException.class);
    }

    private Notification notification(boolean read) {
        return new Notification(UUID.randomUUID(), customer, NotificationType.WELCOME,
                "Title", "Text", read, EmailStatus.PENDING, Instant.now());
    }
}
