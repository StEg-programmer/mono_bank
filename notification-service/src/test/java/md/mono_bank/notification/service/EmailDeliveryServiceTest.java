package md.mono_bank.notification.service;

import java.time.Instant;
import java.util.UUID;
import md.mono_bank.notification.client.CustomerClient;
import md.mono_bank.notification.entity.*;
import md.mono_bank.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.ResourceAccessException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailDeliveryServiceTest {
    @Mock NotificationRepository repository;
    @Mock CustomerClient customer;
    @Mock JavaMailSender mail;
    EmailDeliveryService delivery;
    final Notification notification = new Notification(UUID.randomUUID(), UUID.randomUUID(),
            NotificationType.WELCOME, "Welcome", "Plain text", false,
            EmailStatus.PENDING, Instant.now());

    @BeforeEach
    void setUp() {
        delivery = new EmailDeliveryService(repository, customer, mail, "noreply@minibank.local");
    }

    @Test
    void successfulLookupAndDeliveryMarksSent() {
        when(customer.email(notification.customerId())).thenReturn("customer@example.test");
        delivery.deliver(notification);
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        var order = inOrder(customer, mail, repository);
        order.verify(customer).email(notification.customerId());
        order.verify(mail).send(message.capture());
        order.verify(repository).updateEmailStatus(notification.id(), EmailStatus.SENT);
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@minibank.local");
        assertThat(message.getValue().getTo()).containsExactly("customer@example.test");
        assertThat(message.getValue().getSubject()).isEqualTo(notification.title());
        assertThat(message.getValue().getText()).isEqualTo(notification.text());
    }

    @Test
    void failedCustomerCallLeavesNotificationAndMarksFailed() {
        when(customer.email(notification.customerId())).thenThrow(new ResourceAccessException("timeout"));
        assertThatCode(() -> delivery.deliver(notification)).doesNotThrowAnyException();
        verifyNoInteractions(mail);
        verify(repository).updateEmailStatus(notification.id(), EmailStatus.FAILED);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void failedSmtpAttemptLeavesNotificationAndMarksFailed() {
        when(customer.email(notification.customerId())).thenReturn("customer@example.test");
        doThrow(new MailSendException("offline")).when(mail).send(any(SimpleMailMessage.class));
        assertThatCode(() -> delivery.deliver(notification)).doesNotThrowAnyException();
        verify(repository).updateEmailStatus(notification.id(), EmailStatus.FAILED);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void statusWriteFailureDoesNotEscapeTheBackgroundAttempt() {
        when(customer.email(notification.customerId())).thenReturn("customer@example.test");
        doThrow(new DataAccessResourceFailureException("offline"))
                .when(repository).updateEmailStatus(notification.id(), EmailStatus.SENT);
        assertThatCode(() -> delivery.deliver(notification)).doesNotThrowAnyException();
        verify(repository).updateEmailStatus(notification.id(), EmailStatus.SENT);
    }
}
