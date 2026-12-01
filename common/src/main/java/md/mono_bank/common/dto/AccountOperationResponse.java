package md.mono_bank.common.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountOperationResponse(UUID id, UUID transactionId) {
}
