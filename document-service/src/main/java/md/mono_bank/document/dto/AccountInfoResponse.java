package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountInfoResponse(
        UUID customerId,
        String accountNumber,
        String currency) {
}
