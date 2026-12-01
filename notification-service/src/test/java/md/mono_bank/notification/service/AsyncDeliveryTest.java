package md.mono_bank.notification.service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import md.mono_bank.notification.client.CustomerClient;
import md.mono_bank.notification.config.NotificationConfiguration;
import md.mono_bank.notification.entity.*;
import md.mono_bank.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig({NotificationConfiguration.class, EmailDeliveryService.class})
class AsyncDeliveryTest {
    @MockitoBean NotificationRepository repository;
    @MockitoBean CustomerClient customer;
    @MockitoBean JavaMailSender mail;
    @Autowired EmailDeliveryService delivery;

    @Test
    void realSpringProxyRunsDeliveryOnSeparateExecutorThread() throws Exception {
        var notification = new Notification(UUID.randomUUID(), UUID.randomUUID(),
                NotificationType.WELCOME, "Title", "Text", false, EmailStatus.PENDING, Instant.now());
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var thread = new AtomicReference<String>();
        when(customer.email(notification.customerId())).thenAnswer(call -> {
            thread.set(Thread.currentThread().getName());
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test did not release delivery");
            }
            return "customer@example.test";
        });
        assertThat(AopUtils.isAopProxy(delivery)).isTrue();
        try {
            delivery.deliver(notification);
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(thread.get()).startsWith("notification-email-");
            verifyNoInteractions(mail, repository);
        } finally {
            release.countDown();
        }
        verify(repository, timeout(3000)).updateEmailStatus(notification.id(), EmailStatus.SENT);
    }
}
