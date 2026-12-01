package md.mono_bank.document.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import md.mono_bank.document.entity.DocumentType;

public record CreateDocumentRequest(
        @NotNull DocumentType type,
        @NotNull UUID sourceId,
        LocalDate from,
        LocalDate to) {
}
