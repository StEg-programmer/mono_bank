package md.mono_bank.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.dto.AuditEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EventsTest {
    @Test
    void auditPreservesActorAffectedCustomerAndExplicitDetails() {
        var transport = new RecordingTransport(false);
        var events = new Events(transport, "notification", "audit", "credit-service");
        UUID actor = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        UUID loan = UUID.randomUUID();
        Map<String, Object> details = Map.of("amount", new BigDecimal("10000.00"), "currency", "MDL");

        events.emit(actor, customer, "LOAN_APPROVED", "Title", "Text", "LOAN_APPROVED", loan, details);

        assertEquals(new AuditEvent("credit-service", "LOAN_APPROVED", actor, customer, loan, details),
                transport.sent.get(1));
    }

    @Test
    void notificationAndAuditFailuresDoNotEscapeAndAuditIsStillAttempted() {
        var transport = new RecordingTransport(true);
        var events = new Events(transport, "notification", "audit", "card-service");
        assertDoesNotThrow(() -> events.emit(UUID.randomUUID(), UUID.randomUUID(),
                "CARD_PAYMENT", "Title", "Text", "CARD_PAYMENT", UUID.randomUUID(), Map.of()));
        assertEquals(2, transport.sent.size());
    }

    private static class RecordingTransport extends RemoteApi {
        private final List<Object> sent = new ArrayList<>();
        private final boolean fail;

        RecordingTransport(boolean fail) {
            super(new ObjectMapper());
            this.fail = fail;
        }

        @Override
        public void send(String baseUrl, String path, Object body) {
            sent.add(body);
            if (fail) {
                throw ApiException.unavailable();
            }
        }
    }
}
