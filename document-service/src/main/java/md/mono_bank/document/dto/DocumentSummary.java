package md.mono_bank.document.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.mono_bank.document.entity.BankDocument;
import md.mono_bank.document.entity.DocumentType;

public record DocumentSummary(UUID id, UUID customerId, DocumentType type, UUID sourceId,
                              LocalDate periodFrom, LocalDate periodTo, Instant createdAt) {
    public static DocumentSummary from(BankDocument document) {
        return new DocumentSummary(document.id(), document.customerId(), document.type(), document.sourceId(),
                document.periodFrom(), document.periodTo(), document.createdAt());
    }
}
