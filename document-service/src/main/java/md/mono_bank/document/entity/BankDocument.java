package md.mono_bank.document.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("documents")
public record BankDocument(
        @Id UUID id,
        UUID customerId,
        DocumentType type,
        UUID sourceId,
        LocalDate periodFrom,
        LocalDate periodTo,
        DocumentData data,
        Instant createdAt) {
}
