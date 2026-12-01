package md.mono_bank.audit.service;

import md.mono_bank.audit.dto.AuditEventRequest;
import md.mono_bank.audit.entity.AuditEvent;
import md.mono_bank.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditServiceTest {

    @Mock
    private AuditEventRepository repository;
    @Mock
    private MongoTemplate mongo;

    private AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(repository, mongo);
        when(repository.save(any(AuditEvent.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void passwordsAndTokensNeverGetIntoTheJournal() {
        Map<String, Object> details = new HashMap<>();
        details.put("amount", "150.00");
        details.put("password", "Secret123");
        details.put("accessToken", "eyJhbGciOi...");
        details.put("clientSecret", "x");

        service.save(new AuditEventRequest("auth-service", "USER_REGISTERED",
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), details));

        ArgumentCaptor<AuditEvent> saved = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getDetails()).containsOnlyKeys("amount");
    }

    @Test
    void eventKeepsWhoWhatAndWhen() {
        UUID user = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        UUID resource = UUID.randomUUID();

        service.save(new AuditEventRequest("account-service", "TRANSFER_COMPLETED", user, customer, resource, null));

        ArgumentCaptor<AuditEvent> saved = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).save(saved.capture());
        AuditEvent e = saved.getValue();
        assertThat(e.getServiceName()).isEqualTo("account-service");
        assertThat(e.getAction()).isEqualTo("TRANSFER_COMPLETED");
        assertThat(e.getUserId()).isEqualTo(user.toString());
        assertThat(e.getCustomerId()).isEqualTo(customer.toString());
        assertThat(e.getResourceId()).isEqualTo(resource.toString());
        assertThat(e.getTimestamp()).isNotNull();
        assertThat(e.getDetails()).isEmpty();          // null превращается в пустую карту
    }
}
